package to.kryo.hold

import android.app.*
import android.appwidget.*
import android.content.*
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import java.time.YearMonth

fun mainIntent(c:Context)=Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
private const val flags=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
fun mainPending(c:Context,action:String="today") = PendingIntent.getActivity(c,action.hashCode(),mainIntent(c).setAction("to.kryo.hold."+action),flags)
object Signals {
    private lateinit var c:Context
    private val nm get()=c.getSystemService(NotificationManager::class.java)
    private var ids=setOf<Int>()
    fun init(context:Context) {
        c=context
        nm.createNotificationChannel(NotificationChannel("timers","Passes and Focus",NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("gate","Check In",NotificationManager.IMPORTANCE_HIGH))
        LiveTimers.init()
        ids=nm.activeNotifications.filter{it.tag==null && it.id!=89}.map{it.id}.filter{it!=77}.toSet()
    }
    fun fallback(pkg:String) {
        if(!notices(c))return
        val action=mainIntent(c).setAction("to.kryo.hold.check").putExtra("blocked",pkg)
        val n=NotificationCompat.Builder(c,"gate").setSmallIcon(R.drawable.door).setContentTitle("Check In")
            .setContentText("Ask ${Store.s.profile.name} before opening ${label(pkg)}.").setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(c,77,action,flags)).build()
        runCatching {nm.notify(77,n)}
    }
    fun update(s:State) {
        val t=now()
        val active=mutableSetOf<Int>()
        val allowed=notices(c)
        fun timer(number:Int,title:String,until:Long,action:String="today") {
            if(!allowed || until<=t) return
            val n=NotificationCompat.Builder(c,"timers").setSmallIcon(R.drawable.door).setContentTitle(title)
                .setContentText("Until ${clock(until)}").setContentIntent(mainPending(c,action))
                .setWhen(until).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                .setOngoing(true).setOnlyAlertOnce(true).setTimeoutAfter(until-t)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
            runCatching{nm.notify(number,n)}
            active.add(number)
        }
        LiveTimers.passes(s)
        s.focus?.let{ if(it.paused==null) timer(60,if(it.resting)"Focus break" else "Focus · Round ${it.round}",it.until,"focus") }
        val e=s.emergency
        val nextMonth=start(YearMonth.from(local(t)).plusMonths(1).atDay(1))
        (ids-active).forEach{nm.cancel(it)}
        ids=active
        val alarm=c.getSystemService(AlarmManager::class.java)
        val pending=PendingIntent.getBroadcast(c,1,Intent(c,Wake::class.java).setAction("to.kryo.hold.tick"),flags)
        val deadlines=s.passes.filter{it.frozen==null}.map{it.until}+s.holds.map{it.until}+s.snoozeUntil+s.wallet.map{it.expires}+listOfNotNull(s.focus?.takeIf{it.paused==null}?.until,
            if(e.active(t))minOf(t+e.balance(t),nextMonth) else null,if(s.ready)start(day(t).plusDays(1)) else null)
        val next=deadlines.filter{it>t}.minOrNull()
        if(next!=null)alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,pending) else alarm.cancel(pending)
        TodayWidget.refresh(c)
        TileService.requestListeningState(c,ComponentName(c,FocusTile::class.java))
    }
}
class Wake:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        if(intent.action==Intent.ACTION_PACKAGE_REMOVED && !intent.getBooleanExtra(Intent.EXTRA_REPLACING,false)){
            val pkg=intent.data?.schemeSpecificPart
            Store.edit{s->s.copy(passes=s.passes.filterNot{it.pkg==pkg},holds=s.holds.filterNot{it.pkg==pkg})}
        }
        Guard.live?.resetIfClockChanged(intent.action)
        Store.clockChange()
        Store.refreshApps()
        Meter.sync(true)
        Guard.live?.check()
    }
}
private fun Guard.resetIfClockChanged(action:String?) {
    if(action==Intent.ACTION_TIME_CHANGED) resetTime()
}
class TodayWidget:AppWidgetProvider() {
    override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray){refresh(c);Meter.sync(true)}
    companion object {
        fun refresh(c:Context) {
            val m=AppWidgetManager.getInstance(c)
            val ids=m.getAppWidgetIds(ComponentName(c,TodayWidget::class.java))
            if(ids.isEmpty())return
            val s=Store.s
            val t=now()
            val v=RemoteViews(c.packageName,R.layout.today)
            val totals=s.totals(t)
            val worst=s.worstLimit(t)
            val detail=worst?.let{
                val name=if(it.apps.size==1)label(it.apps.first()) else it.title
                "${name.take(15)}  ${span(it.minutes*MIN-it.used(totals))} left"
            }?:"No daily limits"
            val a=s.widgetPass(t)
            val paused=if(a?.frozen!=null)"\nPass paused  ${left(a.frozen)}" else ""
            v.setTextViewText(R.id.numbers,if(!s.ready)"Finish setup" else if(usagePermission(c))"${span(totals.values.sum())}  /  Bank ${left(s.bank(t))}\n$detail$paused" else "Grant Usage Access")
            val running=a!=null && a.frozen==null
            v.setViewVisibility(R.id.passTime,if(running)android.view.View.VISIBLE else android.view.View.GONE)
            v.setChronometerCountDown(R.id.passTime,true)
            v.setChronometer(R.id.passTime,android.os.SystemClock.elapsedRealtime()+(a?.remaining(t)?:0),"Pass  %s",running)
            v.setTextViewText(R.id.focus,when {
                s.focus==null -> ">  Start Focus"
                s.focus.paused!=null -> "II  Paused"
                s.focus.resting -> "//  Break"
                else -> "//  Focus  ·  ${clock(s.focus.until)}"
            })
            v.setOnClickPendingIntent(R.id.today,mainPending(c))
            v.setOnClickPendingIntent(R.id.focus,mainPending(c,"quick"))
            m.updateAppWidget(ids,v)
        }
    }
}
class FocusTile:TileService() {
    override fun onStartListening(){super.onStartListening();draw()}
    private fun draw() {
        val tile=qsTile?:return
        val on=Store.s.focus!=null
        tile.label=if(on)"Stop Focus" else "Start Focus"
        tile.state=if(on)Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if(Build.VERSION.SDK_INT>=29){
            val f=Store.s.focus
            tile.subtitle=when{
                f==null -> "25 min"
                f.paused!=null -> "II  Paused"
                f.resting -> "//  Break"
                else -> "Until ${clock(f.until)}"
            }
        }
        tile.updateTile()
    }
    override fun onClick() {
        super.onClick()
        if(isLocked) {unlockAndRun{activate()};return}
        activate()
    }
    private fun activate(){
        val s=Store.s
        if(s.focus==null && !s.emergency.active(now()) && Store.startFocus(Setup(apps=s.apps()))){draw();return}
        val screen=if(s.focus!=null)"stop" else "focus"
        if(Build.VERSION.SDK_INT>=34) startActivityAndCollapse(mainPending(this,screen))
        else startActivityAndCollapse(mainIntent(this).setAction("to.kryo.hold."+screen))
    }
}
