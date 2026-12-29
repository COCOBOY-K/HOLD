package to.kryo.hold

import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.*

const val MIN = 60000L
const val DAY = 1440 * MIN
fun id() = UUID.randomUUID().toString()
fun now() = System.currentTimeMillis()
fun local(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())
fun day(t: Long) = local(t).toLocalDate()
fun start(d: LocalDate) = d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
fun month(t: Long) = YearMonth.from(local(t)).toString()
fun clock(t: Long) = local(t).format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
fun stamp(t: Long) = local(t).format(DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.US))
fun hhmm(minutes: Int) = "%02d:%02d".format(Locale.US,minutes/60,minutes%60)
fun left(ms: Long): String {
    val s = ((ms + 999)/1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(Locale.US,s/3600,s/60%60,s%60)
    else "%02d:%02d".format(Locale.US,s/60,s%60)
}
fun span(ms: Long): String {
    val m = ms.coerceAtLeast(0)/MIN
    return when {
        m >= 60 -> "${m/60}h ${m%60}m"
        ms in 1 until MIN -> "<1m"
        else -> "${m}m"
    }
}

data class Limit(val key:String=id(),val title:String="",val apps:Set<String> = emptySet(),val minutes:Int=30) {
    fun used(totals:Map<String,Long>) = apps.sumOf { totals[it] ?: 0L }
}
data class Schedule(val key:String=id(),val title:String="",val apps:Set<String> = emptySet(),val from:Int=540,val to:Int=1020,val days:Set<Int> = (1..7).toSet(),val enabled:Boolean=true) {
    fun active(at:ZonedDateTime):Boolean {
        if (!enabled) return false
        val m=at.hour*60+at.minute
        val today=at.dayOfWeek.value in days
        return if (from<to) today && m in from until to
        else (today && m>=from) || (at.minusDays(1).dayOfWeek.value in days && m<to)
    }
}
data class Setup(val name:String="",val apps:Set<String> = emptySet(),val minutes:Int=25,val rest:Int=5,val rounds:Int=1)
data class Focus(val plan:Setup=Setup(),val began:Long=0,val until:Long=0,val round:Int=1,val resting:Boolean=false,val paused:Long?=null) {
    fun remaining(t:Long) = paused ?: (until-t).coerceAtLeast(0)
    fun advance(t:Long):Focus? {
        var f=this
        if(paused!=null) return f
        while(f.until<=t) {
            if(f.resting) f=f.copy(until=f.until+plan.minutes*MIN,round=f.round+1,resting=false)
            else if(f.round>=plan.rounds) return null
            else f=f.copy(until=f.until+plan.rest*MIN,resting=true)
        }
        return f
    }
    fun blocks(pkg:String,t:Long) = advance(t)?.let { it.paused==null && !it.resting && pkg in it.plan.apps } == true
}
data class Access(val pkg:String="",val apps:Set<String> = emptySet(),val began:Long=0,val until:Long=0,val minutes:Int=0,val single:Boolean=false,val frozen:Long?=null,val watch:Watch=Watch(),val borrowed:Long=0,val worked:Long=0,val video:Boolean=false,val checkpoint:Long?=null,val videoMs:Long=0){
    fun remaining(t:Long)=frozen?:(until-t).coerceAtLeast(0)
    fun visit(pkgNow:String?,t:Long):Access=when {
        pkgNow==pkg && frozen!=null -> copy(until=t+frozen,frozen=null,checkpoint=frozen)
        pkgNow!=pkg && frozen==null && until>t -> copy(frozen=until-t,checkpoint=null)
        else -> this
    }
}
data class Cooldown(val pkg:String="",val began:Long=0,val until:Long=0,val reply:String="",val source:String="",val appeal:Boolean=false,val reason:String="")
data class Emergency(val cycle:String="",val remaining:Long=DAY,val started:Long?=null) {
    fun balance(t:Long)=if(cycle!=month(t)) DAY else (remaining-(started?.let { (t-it).coerceAtLeast(0) } ?: 0L)).coerceIn(0,DAY)
    fun active(t:Long)=cycle==month(t) && started!=null && balance(t)>0
    fun label(t:Long)=when {
        active(t) -> "Active"
        balance(t)<=0 -> "Spent"
        balance(t)<DAY -> "Paused"
        else -> "Available"
    }
    fun toggle(t:Long)=Emergency(month(t),balance(t),if(active(t)||balance(t)==0L) null else t)
}
data class Entry(val time:Long=now(),val pkg:String="",val reason:String="",val result:String="",val minutes:Int=0,val style:String="",val strict:Int=0,val reply:String="",val source:String="",val appeal:Boolean=false,val receipt:String="",val amount:Long=0)
data class Profile(val tier:String="mid",val name:String="Telly",val style:String="",val strict:Int=0,val goals:String="",val notes:String="",val custom:String="",val memory:List<String> = emptyList(),val brain:String="Local",val endpoint:String="https://api.openai.com/v1/chat/completions",val model:String=FLAGSHIP,val approved:Set<String> = emptySet())
val personalities=listOf("Gentle","Blunt","Playful","Witty","Encouraging","Reflective","Sceptical","Concise")
val levels=listOf("Lenient","Open to reason","Balanced","Firm","Very firm")
val hints=listOf("Alright.","If it helps.","What for?","Convince me.","No.")
val modes=listOf("Local","API key","Both")
val contexts=listOf("Goals","Notes","Memory","Instructions","Recent reasons")
data class Block(val cause:String,val limit:Limit?=null,val hold:Cooldown?=null)
data class State(
    val wallet:List<Deposit> = emptyList(),val creditAt:Long=0,val coach:Boolean=true,
    val nightStart:Int=1380,val nightEnd:Int=360,val snoozed:String="",val snoozeApp:String="",val snoozeUntil:Long=0,
    val version:Int=1,val ready:Boolean=false,val profile:Profile=Profile(),val theme:String="System",
    val limits:List<Limit> = emptyList(),val schedules:List<Schedule> = emptyList(),
    val passes:List<Access> = emptyList(),val holds:List<Cooldown> = emptyList(),
    val emergency:Emergency=Emergency(),val focus:Focus?=null,val favorites:List<Setup> = emptyList(),
    val keepOn:Boolean=false,val events:List<Entry> = emptyList(),val usage:Map<String,Map<String,Long>> = emptyMap(),
    val disclosure:Boolean=false,val since:Long=0,val reduced:Boolean=false,val offset:Long=0,val boot:Int=-1,val haptics:Boolean=true,
    val focusApps:Set<String>?=null,val focusView:String="Center",
    val plans:List<Taper> = emptyList(),val liveUsage:Boolean=true,
    val quarters:Boolean=true,val mutedApps:Set<String> = emptySet(),val milestones:Map<String,Int> = emptyMap(),val milestoneDay:String=""
) {
    fun totals(t:Long)=usage[day(t).toString()].orEmpty()
    fun apps()=(limits.flatMap{it.apps}+plans.flatMap{it.apps}).toSet()
    fun cooldown(pkg:String,t:Long)=holds.find { it.pkg==pkg && t in it.began until it.until }
    fun block(pkg:String,t:Long,totals:Map<String,Long> = totals(t)):Block? {
        if (!ready || !disclosure || emergency.active(t)) return null
        val inFocus=focus?.blocks(pkg,t)==true
        val hold=cooldown(pkg,t)
        if(hold!=null) return Block("Cooling down",hold=hold)
        if(passes.any { pkg in it.apps && t>=it.began && it.remaining(t)>0 && (!inFocus || it.began>=focus!!.began) }) return null
        if(inFocus) return Block("Focus in progress")
        if(pkg==snoozeApp && t<snoozeUntil)return null
        schedules.firstOrNull { pkg in it.apps && it.active(local(t)) }?.let{return Block(it.title)}
        val rule=effective(t).filter { pkg in it.apps && it.used(totals)>=it.minutes*MIN }.minByOrNull { it.apps.size }
        return rule?.let{ Block(if(it.apps.size>1) "Shared limit reached" else "Daily limit reached",it) }
    }
    fun history(pkg:String,t:Long)=events.filter { it.pkg==pkg && day(it.time)==day(t) && it.result in listOf("Hold","Pass") }
    fun spam(pkg:String,reason:String,t:Long):Boolean{
        val attempts=events.filter{it.pkg==pkg && it.result=="Attempt" && t-it.time in 0..15*MIN}
        fun clean(v:String)=v.lowercase(Locale.ROOT).filter{it.isLetterOrDigit()}
        val key=clean(reason)
        return key.isEmpty() || attempts.any{t-it.time<15000 || clean(it.reason)==key} || attempts.count{t-it.time<5*MIN}>=3
    }
    fun cooldownMinutes(pkg:String,t:Long)=5*(1+history(pkg,t).count{it.result=="Hold" && !it.appeal})
    fun log(entry:Entry) = copy(events=events+entry)
    fun emergencyToggle(t:Long):State {
        val next=emergency.toggle(t)
        if(next.balance(t)==0L) return this
        return copy(emergency=next).log(Entry(t,result=if(next.active(t)) "Emergency started" else "Emergency paused",minutes=(next.balance(t)/MIN).toInt()))
    }
    fun tick(t:Long):State {
        val f=focus?.advance(t)
        var s=this
        if(focus!=null && f==null) {
            val end=focus.until+(focus.plan.rounds-focus.round)*(focus.plan.minutes+focus.plan.rest)*MIN-(if(focus.resting) focus.plan.rest*MIN else 0)
            s=s.log(Entry(end,result="Focus complete",minutes=focus.plan.rounds*focus.plan.minutes))
        }
        if(emergency.started!=null && !emergency.active(t)) s=s.log(Entry(minOf(t,emergency.started+emergency.remaining),result="Emergency ended"))
        return s.copy(wallet=wallet.filter{it.expires>t},focus=f,passes=passes.filter{it.remaining(t)>0},holds=holds.filter{it.until>t},
            emergency=when {
                emergency.cycle!=month(t) -> Emergency(month(t))
                emergency.balance(t)==0L -> Emergency(month(t),0)
                else -> emergency
            })
    }
    fun shift(delta:Long) = copy(
        wallet=wallet.map{it.copy(expires=it.expires+delta)},creditAt=if(creditAt==0L)0L else creditAt+delta,
        snoozeUntil=if(snoozeUntil==0L)0L else snoozeUntil+delta,
        passes=passes.map{it.copy(began=it.began+delta,until=it.until+delta)},
        holds=holds.map{it.copy(began=it.began+delta,until=it.until+delta)},
        focus=focus?.copy(began=focus.began+delta,until=focus.until+delta),
        emergency=emergency.copy(started=emergency.started?.plus(delta)))
}
data class Verdict(val pass:Boolean,val minutes:Int,val reply:String,val source:String="Offline rules",val spend:Int=0,val receipt:String="",val video:Boolean=false,val videoMs:Long=0)
data class ReasonContext(val profile:Profile,val reason:String,val hour:Int=12,val over:Int=0,val prior:Int=0,val appeal:Boolean=false)
object Rules {
    private val specific=Regex("""\b(reply|respond|answer|call|message|send|pay|check|confirm|book|upload|post|finish|download|study|submit|read|pick up|look up|watch|learn|follow|meet|order|show|find|text|email|directions|map|address|ticket|train|bus|flight|appointment|homework|recipe|doctor|family|work|class|lecture|meeting|tutorial|video|mum|mom|dad|sent|emergency)\b""")
    private val drift=Regex("""\b(bored|boredom|scroll\w*|doom\w*|nothing|idk|feed|reels|whatever|random|kill time|vibes|addicted|just because)\b""")
    private val duration=Regex("""\b(\d{1,4}(?:\.\d+)?)\s*[- ]?\s*(hours?|hrs?|h|minutes?|mins?|m)\b""")
    private fun requested(text:String)=duration.findAll(text).sumOf {
        ceil((it.groupValues[1].toDoubleOrNull()?:0.0)*if(it.groupValues[2].startsWith('h')) 60 else 1).toInt()
    }.coerceIn(0,1440)
    const val instruction="At 4 or 5 always hold vague requests including boredom, just checking or nothing specific. Require a concrete action and identifiable purpose. Never reward repetition or waive evidence. "
    fun vague(reason:String,strict:Int):Boolean {
        val r=reason.lowercase(Locale.ROOT).trim()
        val words=Regex("[a-z]+").findAll(r).map{it.value}.filter{it.length>1 && it !in setOf("just","the","for","to","my","something","thing","one","please","want","need","quick","really","some","this","that","minute","minutes","now","stuff","only","and","it","very","checking","today","quickly","tomorrow","about","later","soon","right","want","checkin","things","somebody","someone","anything","important","because","see","have","can","for","second","seconds","bit","little","while","before","after")}.toSet()
        return r.isBlank() || strict>=4 && (drift.containsMatchIn(r) || !specific.containsMatchIn(r) || words.size<2 || (strict>=5 && words.size<3 && specific.findAll(r).map{it.value}.distinct().count()<2))
    }
    fun score(c:ReasonContext):Int {
        val r=c.reason.lowercase(Locale.ROOT).trim()
        val words=r.split(Regex("""\W+""")).filter{it.length>1}.toSet()
        val p=c.profile
        val matches=specific.findAll(r).map{it.value}.toSet().size
        val aligned=(p.goals+" "+p.notes+" "+p.memory.joinToString(" ")).lowercase().split(Regex("""\W+""")).any{ it.length>3 && it in words && it !in setOf("with","from","have","this","that","more","time") }
        val high=Regex("""\b(urgent|emergency|hospital|ambulance|doctor|safety)\b""").containsMatchIn(r)
        val bonus=if(p.style=="Sceptical" && matches==0) -1 else if(p.style=="Encouraging" && aligned) 1 else 0
        val custom=when {
            p.custom.contains("stricter",true) -> -1
            p.custom.contains("lenient",true) -> 1
            else -> 0
        }
        return (if(matches>0) 4+min(matches,3) else 0)+(if(words.size>=3) 2 else 0)+
            (if(requested(r)>0) 2 else 0)+(if(aligned) 2 else 0)+(if(high) 9 else 0)+
            bonus+custom-(if(drift.containsMatchIn(r)) 12 else 0)-
            min(2,c.over/30)-min(2,c.prior/3)-(if(c.appeal && words.size<3) 2 else 0)
    }
    fun judge(c:ReasonContext,semantic:Int=0,source:String="Offline rules"):Verdict {
        if(Proof.kind(c.reason)!=Need.None)return Proof.denied()
        val r=c.reason.lowercase(Locale.ROOT)
        val difficulty=c.profile.strict.coerceIn(1,5)
        val pass=!vague(r,difficulty) && score(c)+semantic >= difficulty+2
        val request=requested(r)
        val estimate=when {
            Regex("class|meeting|lecture|film|movie|workshop|study").containsMatchIn(r) -> 60
            Regex("tutorial|course|exercise|training|workout|homework").containsMatchIn(r) -> 35
            Regex("call|interview|read|recipe").containsMatchIn(r) -> 20
            Regex("reply|ticket|address|message|check|text").containsMatchIn(r) -> 5
            else -> 10
        }
        val mins=if(!pass) 0 else if(request>0) request else max(1,(estimate*(1.3-difficulty*0.1)).roundToInt())
        val pair=when(c.profile.style) {
            "Gentle" -> "Take your time. Just this one thing." to "Let's give the feed a moment."
            "Blunt" -> "Get it done. Then out." to "Not a reason. Close it."
            "Playful" -> "Side quest accepted." to "Nice try. The feed can wait."
            "Witty" -> "I'll keep the door on the latch." to "The feed will survive without you."
            "Encouraging" -> "One task. You've got this." to "Keep that promise to yourself."
            "Reflective" -> "Know what done looks like." to "What would feel better in ten minutes?"
            "Sceptical" -> "I'll take your word for it. Once." to "I don't hear a finish line."
            else -> "Go." to "No."
        }
        return Verdict(pass,mins,if(pass) "$mins ${if(mins==1) "minute" else "minutes"}. ${pair.first}" else pair.second,source)
    }
    fun reflect(r:String,p:Profile):String {
        val first=when {
            drift.containsMatchIn(r.lowercase()) -> "When you reach for the feed, what are you hoping will change?"
            r.contains("focus",true) -> "What could you finish in one short Focus session?"
            r.contains("tired",true) -> "Would a screen break or a shorter task help more?"
            p.goals.isNotBlank() -> "Your goal is “${p.goals.take(90)}”. What's one move towards it?"
            else -> "You mentioned “${r.take(64)}”. What would a good stopping point look like?"
        }
        return when(p.style) {
            "Concise" -> "What's the next step?"
            "Blunt" -> "Pick one thing. $first"
            "Playful" -> "Quick side quest. $first"
            "Witty" -> "The algorithm can wait. $first"
            "Encouraging" -> "Small wins count. $first"
            "Gentle" -> "No rush. $first"
            "Sceptical" -> "Be specific. $first"
            else -> first
        }
    }
}
