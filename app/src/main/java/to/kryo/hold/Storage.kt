package to.kryo.hold

import android.app.Application
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import java.time.LocalDate

private val Context.disk by preferencesDataStore(name="hold")
class HoldApp:Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Signals.init(this)
        Updates.schedule(this)
        Store.clockChange()
    }
}
data class Gate(val pkg:String,val cause:String,val rule:Limit?,val whenOpened:Long=now(),val directChat:Boolean=false)
object Store {
    lateinit var app:Context
    val gson=Gson()
    private val key=stringPreferencesKey("state")
    val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val changes=Channel<State>(Channel.CONFLATED)
    var s by mutableStateOf(State())
        private set
    var warning by mutableStateOf("")
    var gate by mutableStateOf<Gate?>(null)
    var visible by mutableStateOf(false)
    var route by mutableStateOf("Today")
    var installed by mutableStateOf(listOf<Launchable>())
    var revision=0
    fun init(c:Context) {
        app=c
        runCatching {
            runBlocking(Dispatchers.IO) {
                val json=app.disk.data.first()[key]
                if(json!=null) gson.fromJson(json,State::class.java) else State()
            }
        }.onSuccess{s=it}.onFailure{warning="Storage unavailable. Reopen HOLD// before setting limits."}
        scope.launch(Dispatchers.IO){
            for(value in changes) {
                try { app.disk.edit { it[key]=gson.toJson(value) } }
                catch(e:Exception) { withContext(Dispatchers.Main){warning="Couldn't save changes. Check free space."} }
            }
        }
        if(LocalModel.ready && s.profile.tier=="mid" && !c.getSharedPreferences("permission",0).getBoolean("tierMigrated",false))put(s.copy(profile=s.profile.copy(tier="mini")),false)
        c.getSharedPreferences("permission",0).edit().putBoolean("tierMigrated",true).apply()
        put(s.copy(passes=s.passes.map{a->
            if(a.frozen==null)a.copy(frozen=(a.checkpoint?:a.remaining(now())).coerceIn(0,a.minutes*MIN),checkpoint=null) else a
        }),false)
        if(s.profile.endpoint=="https://api.openai.com/v1/chat/completions" && s.profile.model=="gpt-4.1-mini" && !Vault.has(s.profile.endpoint))put(s.copy(profile=s.profile.copy(model=FLAGSHIP)),false)
        refreshApps()
    }
    fun put(next:State,notify:Boolean=true) {
        if(next==s) return
        if(s.passes.isNotEmpty() && next.passes!=s.passes) {
            val t=now()
            val old=s.passes.firstOrNull{Guard.live?.foreground in it.apps && it.remaining(t)==0L && it !in next.passes}
            if(old!=null) Guard.live?.noteExpiry(old)
        }
        s=next
        changes.trySend(next)
        if(notify) Signals.update(next)
    }
    fun edit(block:(State)->State)=put(block(s))
    fun profile(block:(Profile)->Profile) = edit {it.copy(profile=block(it.profile))}
    fun refreshApps() {
        scope.launch {
            installed=withContext(Dispatchers.IO){catalogue(app)}
            if(s.plans.isNotEmpty())WeekData.load()
        }
    }
    fun clockChange() {
        val t=now()
        val current=t-SystemClock.elapsedRealtime()
        val boots=Settings.Global.getInt(app.contentResolver,Settings.Global.BOOT_COUNT,-1)
        val change=current-s.offset
        val shifted=if(s.boot==boots && s.offset!=0L && kotlin.math.abs(change)>3000) s.shift(change) else s
        put(shifted.copy(boot=boots,offset=current).tick(t))
        Signals.update(s)
    }
    fun startFocus(plan:Setup):Boolean {
        if(s.focus!=null || plan.apps.isEmpty() || !s.ready || !canEnforce(app)) return false
        val t=now()
        edit { it.copy(focus=Focus(plan,t,t+plan.minutes*MIN)).log(Entry(t,result="Focus started",minutes=plan.minutes*plan.rounds)) }
        return true
    }
    fun stopFocus() {
        if(s.focus!=null) edit {it.copy(focus=null).log(Entry(result="Focus ended early"))}
    }
    fun pauseFocus() {
        val t=now()
        val f=s.focus?.advance(t) ?: return
        edit{it.copy(focus=if(f.paused!=null) f.copy(until=t+f.paused,paused=null) else f.copy(paused=f.remaining(t)))}
    }
    fun finishPass(a:Access,early:Boolean=true){
        val current=s.passes.find{it.pkg==a.pkg && it.began==a.began}?:return
        put(s.finish(current,now(),early))
        LiveTimers.remove(current)
        Guard.live?.leavePass(current.pkg)
    }
    fun visit(pkg:String?,paused:String?=null){
        val t=now()
        if(s.passes.isNotEmpty())put(s.copy(passes=s.passes.map{
            val blocked=s.focus?.let{f->f.blocks(it.pkg,t) && it.began<f.began}==true
            it.visit(if(blocked || paused==it.pkg || s.emergency.active(t))null else pkg,t)
        }))
    }
    fun decide(g:Gate,reason:String,v:Verdict,appeal:Boolean,single:Boolean=false):Access? {
        val t=now()
        val old=s.cooldown(g.pkg,t)
        if(old!=null || s.passes.any{g.pkg in it.apps && it.remaining(t)>0 && (s.focus==null || it.began>=s.focus!!.began)})return null
        val p=s.profile
        val wait=t+s.cooldownMinutes(g.pkg,t)*MIN
        val result=Entry(t,g.pkg,reason,if(v.pass) "Pass" else "Hold",if(v.pass)v.minutes else ceilMinutes(wait-t),p.style,p.strict,v.reply,v.source,appeal,v.receipt)
        val apps=setOf(g.pkg)
        val pass=if(v.pass) Access(g.pkg,apps,t,t+v.budget(),v.minutes,single,v.budget(),borrowed=v.spend*MIN,video=v.video,videoMs=v.videoMs) else null
        val holds=s.holds.filterNot { it.pkg==g.pkg }
        if(v.spend*MIN>s.bank(t))return null
        val clean=s.copy(creditAt=0).log(result).withdraw(g.pkg,t,v.spend*MIN)
        put(if(pass!=null) clean.copy(holds=holds,passes=clean.passes.filterNot{it.pkg==g.pkg}+pass)
        else clean.copy(holds=holds+Cooldown(g.pkg,t,wait,v.reply,v.source,appeal,reason)))
        if(pass!=null)PassPopup.show(label(pass.pkg),"${left(v.budget())} Pass",pass.until)
        return pass
    }
    fun backup()=gson.toJson(s.copy(passes=s.passes.filterNot{it.single || it.video},profile=s.profile.copy(brain="Local",approved=emptySet()),disclosure=false))
    fun replace(value:State) {
        revision++
        Vault.remove()
        gate=null
        Guard.live?.reset()
        put(value.copy(disclosure=s.disclosure && value.ready,boot=-1,offset=0).tick(now()))
        route="Today"
        clockChange()
        refreshApps()
    }
}
fun ceilMinutes(ms:Long)=((ms+MIN-1)/MIN).toInt()
fun validateBackup(raw:String):State {
    val obj=JsonParser.parseString(raw).asJsonObject
    require(obj["version"].asInt==1 && obj.has("profile") && obj.has("events") && obj.has("limits"))
    val s=Gson().fromJson(obj,State::class.java)
    fun validApps(a:Set<String>)=a.isNotEmpty() && a.size<=2000 && a.all{it.length in 1..250 && it.matches(Regex("[a-zA-Z0-9._]+")) && it!="to.kryo.hold"}
    fun validSetup(f:Setup)=validApps(f.apps) && f.minutes in 1..1440 && f.rounds in 1..24 && f.rest in 1..120 && f.name.length<=100
    require(s.wallet.all{it.value in 1..30*MIN && it.expires<=now()+8*DAY} && s.wallet.sumOf{it.value}<=30*MIN)
    require(s.nightStart in 0..1439 && s.nightEnd in 0..1439 && s.snoozeUntil<=now()+10*MIN)
    require(s.milestoneDay.length<=10 && s.mutedApps.all{it.length<=250} && s.milestones.all{it.key.length<=250 && it.value in 0..3})
    require(s.theme in listOf("Light","Dark","System") && s.profile.brain in modes)
    with(s.profile) {
        require(!s.ready || (strict in 1..5 && style in personalities))
        require(name.length<=40 && goals.length+notes.length+custom.length<50000 && memory.all{it.length<=4096})
        require(model.length<=256 && endpoint.length<2048 && approved.all{it in contexts})
    }
    require(s.limits.all { it.key.isNotBlank() && it.title.length<=100 && it.minutes in 1..1440 && validApps(it.apps) })
    require(s.plans.size<=100 && s.plans.all{validApps(it.apps) && it.valid()})
    require(s.schedules.all { it.key.isNotBlank() && it.title.length<=100 && it.days.isNotEmpty() && it.days.all{d->d in 1..7} && it.from in 0..1439 && it.to in 0..1439 && validApps(it.apps) })
    require(s.favorites.all(::validSetup))
    s.focus?.let{require(validSetup(it.plan) && it.round in 1..it.plan.rounds && it.until in 0..(now()+2*DAY) && (it.paused?:0) in 0..DAY)}
    require(s.passes.all { it.borrowed in 0..it.minutes*MIN && it.worked>=0 && it.watch.away in 0..MIN && it.watch.cumulative in 0..2*MIN && it.pkg in it.apps && validApps(it.apps) && it.minutes in 1..1440 && it.minutes*MIN>=(it.frozen?:0L) && (it.frozen?:0L)>=0 && it.until>=it.began })
    require(s.holds.all{it.pkg.isNotBlank() && it.until>it.began && it.reply.length<=4096 && it.reason.length<=4096 && it.source.length<256})
    require(s.events.all{it.result.isNotBlank() && it.pkg.length<=250 && it.time in 0..(now()+DAY) && it.reason.length<=4096 && it.reply.length<=4096 && it.source.length<=256 && it.style.length<=100})
    require(s.usage.all{(d,m)->LocalDate.parse(d).year in 1970..3000 && m.all{(k,v)->k.length<=250 && v in 0..(DAY+2*60*MIN)}})
    require(s.emergency.remaining in 0..DAY && s.emergency.cycle.length<=7)
    return s.copy(profile=s.profile.copy(brain="Local",approved=emptySet()),disclosure=false)
}
