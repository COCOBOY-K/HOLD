package to.kryo.hold

import android.accessibilityservice.AccessibilityService
import android.app.*
import android.app.usage.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.*
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import androidx.core.app.NotificationManagerCompat
import androidx.compose.runtime.*
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.*
import java.time.LocalDate

data class Launchable(val pkg:String,val label:String,val icon:Bitmap?)
fun homeApps(c:Context)=c.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY).map{it.activityInfo.packageName}.toSet()
fun catalogue(c:Context):List<Launchable> {
    val pm=c.packageManager
    val excluded=homeApps(c)+setOf(c.packageName,"com.android.settings","com.android.systemui","com.android.phone","com.android.dialer","com.google.android.dialer","com.android.emergency","com.android.permissioncontroller","com.google.android.permissioncontroller")
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
        .distinctBy{it.activityInfo.packageName}.filter{it.activityInfo.packageName !in excluded}.mapNotNull{info->
            runCatching {Launchable(info.activityInfo.packageName,info.loadLabel(pm).toString(),runCatching{info.loadIcon(pm).toBitmap(96,96)}.getOrNull())}.getOrNull()
        }.sortedBy{it.label.lowercase()}
}
fun label(pkg:String)=Store.installed.firstOrNull{it.pkg==pkg}?.label ?: pkg.substringAfterLast('.').replaceFirstChar{it.uppercase()}
fun usagePermission(c:Context):Boolean {
    val ops=c.getSystemService(AppOpsManager::class.java)
    return runCatching{ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.packageName)==AppOpsManager.MODE_ALLOWED}.getOrDefault(false)
}
fun notices(c:Context)=NotificationManagerCompat.from(c).areNotificationsEnabled()
fun canEnforce(c:Context) = Store.s.disclosure && Guard.live!=null && usagePermission(c)
fun missing(c:Context):String?=when {
    !usagePermission(c) -> "Usage Access"
    !Store.s.disclosure || Guard.live==null -> "Accessibility"
    !Settings.canDrawOverlays(c) -> "Display over other apps (required)"
    !notices(c) -> "Notifications (required)"
    Store.s.effective(now()).isEmpty() && Store.s.schedules.none{it.enabled} && Store.s.focus==null -> "Choose apps"
    else -> null
}
fun openApp(c:Context,pkg:String):Boolean {
    val launch=c.packageManager.getLaunchIntentForPackage(pkg)?:return false
    return runCatching{c.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));true}.getOrDefault(false)
}

object Meter {
    private var running=false
    private var last=0L
    fun sync(force:Boolean=false) {
        val c=Store.app
        val t=now()
        if(running || !usagePermission(c) || (!force && t-last in 0..14999)) return
        val allowed=Store.installed.map{it.pkg}.toSet()+c.packageName+Store.s.apps()
        if(allowed.size<2) return
        last=t
        val revision=Store.revision
        running=true
        val first=maxOf(start(day(t)),Store.s.since)
        Store.scope.launch {
            try {
                val data=withContext(Dispatchers.IO){ query(c,allowed,first,t) }
                if(revision==Store.revision && usagePermission(c) && data.isNotEmpty()){
                    Guard.live?.account()
                    merge(day(t),data)
                    Guard.live?.check()
                }
            } catch(_:Exception) {
                if(usagePermission(c)) Store.warning="Android couldn't return usage. Retrying shortly."
            } finally { running=false }
        }
    }
    fun query(c:Context,allowed:Set<String>,first:Long,t:Long):Map<String,Long> {
        val manager=c.getSystemService(UsageStatsManager::class.java)
        val stream=manager.queryEvents(first-6*60*MIN,t) ?: return emptyMap()
        val e=UsageEvents.Event()
        val totals=mutableMapOf<String,Long>()
        var pkg:String?=null
        var since=first
        fun stop(at:Long) {
            val p=pkg
            if (p!=null && p in allowed && at>since) totals[p]=(totals[p]?:0)+(at-since)
            pkg=null
        }
        while(stream.hasNextEvent()) {
            stream.getNextEvent(e)
            when(e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    stop(e.timeStamp)
                    pkg=e.packageName
                    since=maxOf(e.timeStamp,first)
                }
                UsageEvents.Event.MOVE_TO_BACKGROUND -> if(pkg==e.packageName) stop(e.timeStamp)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN, UsageEvents.Event.KEYGUARD_SHOWN -> stop(e.timeStamp)
            }
        }
        if(pkg!=null && (t<start(day(now())) || pkg==Guard.live?.foreground || Guard.live==null && c.getSystemService(PowerManager::class.java).isInteractive)) stop(t)
        return totals
    }
    fun merge(date:LocalDate,values:Map<String,Long>) {
        val s=Store.s
        val key=date.toString()
        val out=s.usage[key].orEmpty().toMutableMap()
        for((pkg,v) in values) out[pkg]=maxOf(out[pkg]?:0,v)
        Store.put(s.copy(usage=s.usage+(key to out)),false)
    }
}
class Guard:AccessibilityService() {
    companion object { var live by mutableStateOf<Guard?>(null) }
    private val job=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var homes=emptySet<String>()
    private val pop by lazy{HeadsUp(this)}
    private var menu:LimitWindow?=null
    private fun dismissMenu(){
        menu?.close()
        menu=null
    }
    private val pill by lazy{PassWindow(this)}
    private fun clearWindows(){dismissMenu();pop.clear();pill.clear()}
    fun leavePass(pkg:String){
        if(foreground!=pkg)return
        pauseMedia()
        leaving(pkg)
        clearWindows()
        if(!performGlobalAction(GLOBAL_ACTION_HOME)){
            foreground=pkg
            exited=null
            since=now()
        }
    }
    private fun pauseMedia(){
        val audio=getSystemService(android.media.AudioManager::class.java)
        runCatching{
            for(action in listOf(android.view.KeyEvent.ACTION_DOWN,android.view.KeyEvent.ACTION_UP))
                audio.dispatchMediaKeyEvent(android.view.KeyEvent(action,android.view.KeyEvent.KEYCODE_MEDIA_PAUSE))
        }
    }
    private var since=0L
    var foreground:String?=null
        private set
    private var lastWindow=0L
    private var lastTry=0L
    private var launching:String?=null
    private var exited:String?=null
    private var exitTime=0L
    private var retryResume:Job?=null
    fun leaving(pkg:String){
        account()
        exited=pkg
        exitTime=now()
        retryResume?.cancel()
        ended=null
        recent=null
        foreground=null
        launching=null
        Store.gate=null
        Store.visit(null)
    }
    // A window event alone can be emitted by the player losing focus or an overlay closing.
    private fun resumedAfterExit(pkg:String):Boolean{
        val end=now()
        if(end<exitTime || end-exitTime>30000)return true
        return runCatching{
            val stream=getSystemService(UsageStatsManager::class.java).queryEvents(exitTime,end+1)
            val e=UsageEvents.Event()
            var resumed=false
            while(stream.hasNextEvent()){
                stream.getNextEvent(e)
                if(e.eventType==UsageEvents.Event.MOVE_TO_FOREGROUND)resumed=e.packageName==pkg
                if(e.eventType==UsageEvents.Event.MOVE_TO_BACKGROUND && e.packageName==pkg)resumed=false
            }
            resumed
        }.getOrDefault(true)
    }
    private var ended:Access?=null
    fun noteExpiry(a:Access){ended=a}
    private var userPresent=false
    private var recent:String?=null
    private val screen=object:BroadcastReceiver(){
        override fun onReceive(c:Context,i:Intent) {
            if(i.action==Intent.ACTION_SCREEN_OFF) {clearWindows();account();endVisit(null);recent=foreground;foreground=null;userPresent=false}
            else {
                if(!getSystemService(KeyguardManager::class.java).isKeyguardLocked && foreground==null){
                    foreground=recent
                    since=now()
                    recent=null
                }
                userPresent=true
                Meter.sync(true)
                check()
            }
        }
    }
    override fun onServiceConnected() {
        super.onServiceConnected()
        live=this
        homes=homeApps(this)
        userPresent=getSystemService(PowerManager::class.java).isInteractive
        val f=IntentFilter(Intent.ACTION_SCREEN_OFF).apply{addAction(Intent.ACTION_USER_PRESENT);addAction(Intent.ACTION_SCREEN_ON)}
        if(Build.VERSION.SDK_INT>=33) registerReceiver(screen,f,RECEIVER_NOT_EXPORTED) else registerReceiver(screen,f)
        if(userPresent && canEnforce(this) && Store.s.passes.isNotEmpty()){
            val t=now()
            val apps=Store.s.passes.map{it.pkg}
            job.launch{
                val current=withContext(Dispatchers.IO){
                    runCatching{
                        val stream=getSystemService(UsageStatsManager::class.java).queryEvents(t-6*60*MIN,t)
                        val event=UsageEvents.Event()
                        var last:String?=null
                        while(stream.hasNextEvent()){
                            stream.getNextEvent(event)
                            when(event.eventType){
                                UsageEvents.Event.MOVE_TO_FOREGROUND->last=event.packageName
                                UsageEvents.Event.MOVE_TO_BACKGROUND->if(last==event.packageName)last=null
                                UsageEvents.Event.DEVICE_SHUTDOWN->last=null
                            }
                        }
                        last
                    }.getOrNull()
                }
                if(current in apps && lastWindow==0L && foreground==null && userPresent){
                    foreground=current
                    since=now()
                    check()
                }
            }
        }
        Meter.sync(true)
        job.launch {
            var n=0
            while(isActive) {
                delay(500)
                n++
                if(n%4==0) {account();Meter.sync()}
                check()
                if(n%60==0) Signals.update(Store.s)
                if(n%120==0 && Store.s.plans.isNotEmpty())WeekData.load()
            }
        }
    }
    fun holdForeground(){
        clearWindows()
        endVisit(null)
        account()
        since=now()
        foreground=packageName
        launching=null
        recent=null
    }
    fun resetTime(){since=now()}
    fun reset(){Store.visit(null);clearWindows();foreground=null;since=0;launching=null}
    private fun endVisit(next:String?){
        Store.visit(next)
    }
    fun account(t:Long=now()) {
        val p=foreground ?:return
        val a=since
        since=t
        if(a<=0 || t<=a || t-a>DAY || !Store.s.disclosure || !usagePermission(this))return
        if(p!=packageName && Store.installed.none{it.pkg==p} && p !in Store.s.apps())return
        var part=a
        while(part<t) {
            val date=day(part)
            val boundary=minOf(t,start(date.plusDays(1)))
            val v=Store.s.usage[date.toString()]?.get(p) ?: 0L
            Meter.merge(date,mapOf(p to (v+boundary-part)))
            part=boundary
        }
    }
    override fun onAccessibilityEvent(event:AccessibilityEvent?) {
        if(event?.eventType!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED){
            if(event?.packageName?.toString()==foreground && foreground!=null && Store.s.disclosure)pill.touch()
            return
        }
        val p=event.packageName?.toString() ?: return
        if(p==packageName && menu!=null && !Store.visible)return
        if(p==packageName && !Store.visible && event.className?.toString()!=MainActivity::class.java.name)return
        if(p in setOf("android","com.android.systemui","com.android.permissioncontroller","com.google.android.permissioncontroller","com.android.intentresolver") ||
            p==Settings.Secure.getString(contentResolver,Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/'))return
        val t=now()
        retryResume?.cancel()
        if(p==exited && !resumedAfterExit(p)){
            retryResume=job.launch{
                // Usage reporting can arrive a little after Accessibility.
                for(wait in listOf(150L,400L,1000L)){
                    delay(wait)
                    if(exited!=p || !userPresent)return@launch
                    if(resumedAfterExit(p)){
                        exited=null
                        account()
                        clearWindows()
                        endVisit(p)
                        foreground=p
                        since=now()
                        check()
                        return@launch
                    }
                }
            }
            return
        }
        if(p==exited)exited=null
        if(p==foreground && t-lastWindow in 0..160) return
        lastWindow=t
        account(t)
        if(p!=foreground){clearWindows();endVisit(p)}
        foreground=if(p in homes) null else p
        since=t
        if(p==packageName){launching=null;return}
        if(p!=launching) launching=null
        if(Store.gate!=null && !Store.visible && t-lastTry>750 && p!=Store.gate?.pkg) Store.gate=null
        check()
    }
    fun check() {
        val t=now()
        val currentApp=foreground.takeIf{userPresent && canEnforce(this) && !getSystemService(KeyguardManager::class.java).isKeyguardLocked}
        val paused=pill.update(currentApp,t)
        Store.visit(currentApp?.takeIf{it==foreground},paused)
        val before=Store.s
        val s=before.tick(t)
        if(s!=before) Store.put(s)
        val p=foreground ?:return clearWindows()
        if(p==packageName || !s.ready || !userPresent || !canEnforce(this) || getSystemService(KeyguardManager::class.java).isKeyguardLocked) return clearWindows()
        if(menu!=null && s.emergency.active(t))dismissMenu()
        if(Store.visible && Store.gate?.pkg==p) {holdForeground();return}
        if(s.snoozeApp==p && t<s.snoozeUntil && s.block(p,t)==null){
            dismissMenu()
            launching=null
            return pop.clear()
        }
        if(launching==p && t-lastTry in 0..1600) return
        val totals=s.totals(t)
        val expired=ended?.takeIf{p in it.apps && t-it.until in 0..8000}
        val current=totals+(p to ((totals[p]?:0L)+(t-since).coerceAtLeast(0)))
        val b=s.block(p,t,current)
            ?: if(expired!=null && !s.emergency.active(t) && s.passes.none{p in it.apps}) Block("Pass over") else {
                if(menu?.gate?.cause=="Pass over" && !s.emergency.active(t) && s.passes.none{p in it.apps})return
                dismissMenu()
                return pop.update(p,s,current,t)
            }
        if(menu!=null && Settings.canDrawOverlays(this))return
        clearWindows()
        pauseMedia()
        LiveTimers.leave()
        ended=null
        lastTry=t
        launching=p
        val gate=Gate(p,if(expired!=null)"Pass over" else b.cause,b.limit,t)
        val window=LimitWindow(this,gate)
        if(Settings.canDrawOverlays(this) && window.show{chat->
            pauseMedia()
            job.launch{
                if(chat)delay(240)
                if(menu!==window)return@launch
                if(foreground!=p || !canEnforce(this@Guard) || !userPresent || Store.s.emergency.active(now()))return@launch
                if(chat){dismissMenu();present(gate.copy(directChat=true))}
                else{
                    leaving(p)
                    if(!performGlobalAction(GLOBAL_ACTION_HOME)){
                        exited=null
                        foreground=p
                        since=now()
                    }
                    // Let the launcher take focus before detaching the overlay.
                    delay(450)
                    if(menu===window)dismissMenu()
                }
            }
        })menu=window
        else job.launch{
            delay(300)
            if(foreground==p && userPresent && canEnforce(this@Guard) && !Store.s.emergency.active(now())){
                performGlobalAction(GLOBAL_ACTION_HOME)
                Signals.fallback(p)
            }
        }
    }
    private fun present(gate:Gate){
        val p=gate.pkg
        lastTry=now()
        Store.gate=gate
        val intent=mainIntent(this).addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        runCatching{startActivity(intent)}
        job.launch {
            delay(950)
            if(launching==p && !Store.visible && foreground==p && Store.gate==gate) {
                performGlobalAction(GLOBAL_ACTION_HOME)
                Signals.fallback(p)
                foreground=null
            }
        }
    }
    override fun onInterrupt() {account();reset()}
    override fun onUnbind(intent:Intent?):Boolean { close();return super.onUnbind(intent) }
    override fun onDestroy(){ close();super.onDestroy() }
    private fun close(){
        if(live===this){
            account()
            clearWindows()
            Store.visit(null)
            live=null
            runCatching{unregisterReceiver(screen)}
            job.cancel()
        }
    }
}
