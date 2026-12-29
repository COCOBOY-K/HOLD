package to.kryo.hold

import java.util.Locale
import kotlin.math.min

fun State.widgetPass(t:Long)=passes.filter{it.remaining(t)>0}.minByOrNull{if(it.frozen==null)0 else 1}
fun State.worstLimit(t:Long)=effective(t).maxByOrNull{it.used(totals(t))}
fun requiredMask(overlay:Boolean,notifications:Boolean)=(if(overlay)0 else 1) or (if(notifications)0 else 2)
const val bankTerms="30 min maximum. Each deposit expires after 7 days. Spend whole minutes from the vault. Emergency and borrowed time don’t earn deposits."
data class Deposit(val expires:Long=0,val value:Long=0)
fun State.bank(t:Long)=wallet.filter{it.expires>t}.sumOf{it.value}.coerceIn(0,30*MIN)
fun State.withdraw(pkg:String,t:Long,amount:Long):State{
    if(amount<=0 || amount>bank(t))return this
    var needed=amount
    val rest=wallet.filter{it.expires>t}.sortedBy{it.expires}.mapNotNull{
        val take=min(it.value,needed)
        needed-=take
        if(take==it.value)null else it.copy(value=it.value-take)
    }
    return copy(wallet=rest).log(Entry(t,pkg,result="Bank withdrawal",amount=amount))
}
fun State.finish(a:Access,t:Long,early:Boolean=true):State{
    if(a !in passes)return this
    val out=copy(passes=passes-a)
    val left=a.remaining(t)
    if(!early || left<=0 || a.watch.over || a.borrowed>=a.minutes*MIN || a.worked==0L && left>=(videoBudget(a.videoMs).takeIf{it>0}?:a.minutes*MIN))return out.log(Entry(t,a.pkg,result="Pass ended",reply=if(!early || a.watch.over)"That's a new video. Pass over." else "Time up."))
    val unused=(left-a.borrowed).coerceAtLeast(0)
    val amount=min(unused,30*MIN-bank(t))
    val earned=a.worked>=5000 && unused>=15000
    val saved=out.copy(creditAt=if(earned)t else creditAt).log(Entry(t,a.pkg,result="Finished early",amount=unused,
        reply=when{unused==0L->"No new time to bank.";amount<unused->"Bank cap reached.";else->"You left time on the clock."}))
    return if(amount==0L)saved else saved.copy(wallet=wallet.filter{it.expires>t}+Deposit(t+7*DAY,amount)).log(Entry(t,a.pkg,result="Bank deposit",amount=amount))
}
fun State.credit(t:Long)=if(creditAt<=0)0 else when(t-creditAt){
    in 0 until DAY->2
    in DAY until 3*DAY->1
    else->0
}
fun State.atNight(t:Long):Boolean{
    val m=local(t).let{it.hour*60+it.minute}
    return if(nightStart<nightEnd)m in nightStart until nightEnd else nightStart!=nightEnd && (m>=nightStart || m<nightEnd)
}
fun State.canSnooze(pkg:String,t:Long)=ready && disclosure && snoozed<day(t).toString() && snoozeUntil<=t && focus==null && cooldown(pkg,t)==null && block(pkg,t)?.limit!=null
fun State.snooze(pkg:String,t:Long)=if(!canSnooze(pkg,t))this else copy(snoozed=day(t).toString(),snoozeApp=pkg,snoozeUntil=t+10*MIN).log(Entry(t,pkg,result="Limit snoozed",minutes=10))
private val ignore="the for and was have that this with just want need one please quick quickly some today again can could will would like from going into about now only minutes minute mins get got me my to".split(" ").toSet()
private val synonyms=listOf("reply respond answer replying responding text texting message messages messaging dm chat chats dms","see watch watching view look play viewing","movie video clip reel videos clips","mother mom mum mama","father dad papa","sent shared forwarded linked","study studying learn learning","friend buddy mate","check checking read reading","job work office","homework assignment").flatMap{line->line.split(" ").map{it to line.substringBefore(" ")}}.toMap()
private fun terms(text:String)=Regex("""[\p{L}]{2,}""").findAll(text.lowercase(Locale.ROOT)).map{it.value}.filter{it !in ignore}.map{synonyms[it]?:it.removeSuffix("ing")}.toSet()
fun similar(a:String,b:String):Boolean{
    val x=terms(a)
    val y=terms(b)
    return if(x.isEmpty() || y.isEmpty())a.trim().equals(b.trim(),true) else x.intersect(y).size*3 >= (x+y).size*2
}
fun State.repeatReason(pkg:String,reason:String,t:Long,receipt:String):Boolean{
    val yesterday=day(t).minusDays(1)
    val past=events.filter{it.pkg==pkg && it.result in listOf("Hold","Pass") && day(it.time)==yesterday}
    if(receipt.isNotBlank())return past.any{it.receipt==receipt}
    return past.any{similar(reason,it.reason)}
}
fun State.review(pkg:String,reason:String,base:Verdict,t:Long,receipt:String="",requestBank:Boolean=false,video:Boolean=false):Verdict{
    val repeat=repeatReason(pkg,reason,t,receipt)
    val night=atNight(t)
    val later=snoozed==day(t).toString()
    val trust=credit(t)
    val notes=buildList{
        if(repeat)add("I heard that yesterday. I need more this time.")
        if(night)add("It’s night. I’m keeping this tight.")
        if(later)add("You used today’s snooze, so I’m stricter.")
        if(trust>0)add(if(trust==2)"You finished early. That counts." else "A little credit left for finishing early.")
    }
    val penalty=(if(repeat)3 else 0)+(if(night)1 else 0)+(if(later)1 else 0)
    val c=ReasonContext(profile,reason)
    val specific=!Rules.vague(reason,4)
    val strength=Rules.score(c)+if(receipt.isBlank())0 else 4
    val credible=specific || receipt.isNotBlank()
    val pass=base.pass && (penalty==0 || strength+trust>=profile.strict+2+penalty && (credible || profile.strict<3))
    val cut=100-(if(night)30 else 0)-(if(repeat)25 else 0)-(if(later)15 else 0)
    val normal=if(pass)(base.minutes*cut/100).coerceAtLeast(1) else 0
    val spend=if(pass && requestBank && credible && !repeat && strength>=profile.strict+3+penalty)
        minOf((bank(t)/MIN).toInt(),if(night)1 else 3,normal,1440-normal) else 0
    val total=(normal+spend+if(pass && trust==2 && penalty==0 && receipt.isEmpty() && credible && normal<30)1 else 0).coerceAtMost(1440)
    val answer=when{
        !base.pass->base.reply
        !pass->"Hold. Come back with a clearer task."
        total!=base.minutes || penalty>0->"I'll give you $total min for that."
        else->base.reply
    }
    val extra=if(requestBank && pass)if(spend>0)" $spend min from your bank." else " I’m leaving your bank alone." else ""
    return Verdict(pass,total,(notes+answer).joinToString(" ")+extra,base.source,spend,receipt,video)
}

data class Frame(val key:String="",val playing:Boolean=false,val ended:Boolean=false,val paused:Boolean=false,val duration:Long=0,val ad:Boolean=false,val mediaId:String="")
data class Watch(val key:String="",val away:Long=0,val cumulative:Long=0,val quiet:Long=0,val idle:Long=0,val prompt:Long=-1,val acknowledged:Boolean=false,val other:String="",val switched:Boolean=false){
    val over get()=switched || away>=MIN || cumulative>=2*MIN
    val done get()=prompt>=15000
    fun keep()=copy(prompt=-1,quiet=0,idle=0,acknowledged=true)
    fun step(f:Frame,ms:Long,touched:Boolean=false):Watch{
        val lock=key.ifEmpty{if(f.playing && !f.ad)f.key else ""}
        val different=lock.isNotEmpty() && (f.ad || f.key.isNotEmpty() && f.key!=lock)
        val returned=lock.isNotEmpty() && f.key==lock && !f.ad
        val candidate=if(different && !f.ad && f.playing)f.key else ""
        val second=other.isNotEmpty() && candidate.isNotEmpty() && other!=candidate
        val tracked=if(returned)"" else candidate.ifEmpty{other}
        val wrong=different || away>0 && f.key.isEmpty()
        val ad=if(wrong)min(MIN,away+ms) else 0
        val sum=min(2*MIN,cumulative+if(wrong)ms else 0)
        val playing=f.playing && !f.ended
        val ack=acknowledged && !playing
        val stopped=if(!wrong && lock.isNotEmpty() && !playing && !ack)quiet+ms else 0
        val still=if(playing || touched || wrong)0 else idle+ms
        val ask=if(wrong || playing)-1L else if(prompt>=0)prompt+ms else if((f.ended && !ack && lock.isNotEmpty()) || stopped>=30000 || still>=2*MIN)0L else -1L
        return Watch(lock,ad,sum,stopped,still,ask,ack,tracked,switched || second)
    }
}

fun youtube(pkg:String)=pkg=="com.google.android.youtube"
fun videoDecision(reason:String,link:String,model:Boolean):Boolean{
    val text=reason.lowercase()
    if(Regex("""(?i)(youtu\.be/|youtube\.com/(watch\?|shorts/)|/(reel|video)s?/)""").containsMatchIn(link+" "+text))return true
    if(Regex("""\b(video call|chat|browse|scroll|feed|upload|comment|videos|playlist|messages|reply|post a video)\b""").containsMatchIn(text))return false
    return model || Regex("""\b(video|clip|tutorial|lecture|reel|film|movie|episode|short)\b""").containsMatchIn(text) ||
        Regex("""\b(watch|finish)\b.*\b(on youtube|documentary|highlights)\b""").containsMatchIn(text)
}
fun videoBudget(ms:Long)=if(ms in 1000..(DAY-2*MIN))ms+2*MIN else 0L
fun Verdict.budget()=videoBudget(videoMs).takeIf{it>0}?:minutes*MIN
fun Access.fitVideo(f:Frame,t:Long):Access{
    if(!video || !youtube(pkg) || !f.playing || f.ad || f.key.isBlank() || watch.key.isNotEmpty())return this
    val total=videoBudget(f.duration)
    if(total==0L || videoMs==f.duration)return this
    val left=(total-worked).coerceAtLeast(0)
    return copy(videoMs=f.duration,minutes=((total+MIN-1)/MIN).toInt(),until=t+left,frozen=if(frozen==null)null else left,checkpoint=left)
}

fun ringMinutes(x:Float,y:Float,max:Int):Int{
    if(max<1)return 0
    val phase=kotlin.math.atan2(x.toDouble(),-y.toDouble())/(2*Math.PI)
    return Math.round((if(phase<=0)1+phase else phase)*max).toInt().coerceIn(1,max)
}
fun State.spendVault(pkg:String,minutes:Int,t:Long):State?{
    if(!ready || !disclosure || pkg.isBlank() || minutes !in 1..30 || minutes*MIN>bank(t))return null
    if(emergency.active(t) || focus?.blocks(pkg,t)==true || cooldown(pkg,t)!=null || snoozeApp==pkg && snoozeUntil>t)return null
    if(passes.any{pkg in it.apps && it.remaining(t)>0})return null
    val ms=minutes*MIN
    val a=Access(pkg,setOf(pkg),t,t+ms,minutes,frozen=ms,borrowed=ms)
    return withdraw(pkg,t,ms).copy(passes=passes+a).log(Entry(t,pkg,result="Pass",minutes=minutes,reply="From your vault."))
}
