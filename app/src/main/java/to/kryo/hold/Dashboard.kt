package to.kryo.hold

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

@Composable fun EmergencyCard(after:(()->Unit)?=null) {
    val t=LocalTimeNow.current
    val view=androidx.compose.ui.platform.LocalView.current
    val e=Store.s.emergency
    val next=YearMonth.from(local(t)).plusMonths(1).atDay(1)
    val action=when(e.label(t)){
        "Active"->"Pause Emergency Pass"
        "Paused"->"Resume Emergency Pass"
        else -> "Use Emergency Pass"
    }
    var confirm by remember{mutableStateOf(false)}
    Panel {
        Explain("Emergency Pass")
        Tag("Emergency Pass  /  ${e.label(t)}")
        Flap(left(e.balance(t)),30,fg)
        Copy("24 hours each month. Overrides every limit and Focus. Resets ${next.format(DateTimeFormatter.ofPattern("d MMM yyyy",Locale.US))}.")
        if(e.balance(t)>0) Wide(action,false){
            if(e.active(t))Store.edit{it.emergencyToggle(now())} else confirm=true
        }
    }
    if(confirm)Confirm("$action?","All protected apps will open. Pause on Today to keep the remaining time.","$action",{confirm=false}){
        buzz(view,Pulse.Warning)
        Store.edit{it.emergencyToggle(now())}
        val end=minOf(now()+Store.s.emergency.balance(now()),start(next))
        PassPopup.show("Emergency Pass",left(end-now()),end)
        confirm=false
        after?.invoke()
    }
}
@Composable fun Today() {
    val c=LocalContext.current
    val t=LocalTimeNow.current
    val s=Store.s
    val totals=s.totals(t)
    val missing=missing(c)
    val streak=s.streak(t)
    val rules=s.effective(t)
    val ratio=if(rules.isEmpty())0 else (100.0*rules.sumOf{it.used(totals)}/(rules.sumOf{it.minutes}*MIN)).roundToInt()
    val focus=s.focus
    val phrases=listOf("The feed will survive without you.","One question before you scroll.","Leave when the task is done.","Bored is a perfectly good place to start.","Open it on purpose.","The next video can wait.","Make the last scroll the last one.")
    Form {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
            Mark(Modifier.width(116.dp),false)
            Action("Menu  =",primary=false,small=true){go("Menu")}
        }
        if(missing!=null)Panel {
            Px("Not protecting yet",21,bold=true)
            Copy("$missing needed.${if(missing=="Accessibility" && s.disclosure)" Check the service is connected and battery settings allow it to run." else ""}")
            Wide(if(missing=="Choose apps")"Add a limit" else "Check permissions"){go(if(missing=="Choose apps")"Limits" else "Permissions")}
        }
        if(s.emergency.active(t)) EmergencyCard()
        Box(Modifier.fillMaxWidth().clip(cardShape).background(card).border(1.dp,edge,cardShape).height(264.dp)) {
            Flux(Field.Header,Modifier.fillMaxSize())
            Column(Modifier.fillMaxWidth().padding(top=20.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Tag("Today   /   ${local(t).format(DateTimeFormatter.ofPattern("EEE d MMM",Locale.US))}")
                Px(if(usagePermission(c))span(totals.values.sum()) else "—",52,bold=true)
                Copy(if(rules.isEmpty())"On screen" else "$ratio% of daily limits",size=13)
                Telly(if(focus!=null)"sleep" else "look",96)
            }
        }
        Wide(if(focus!=null)"${if(focus.paused==null)"Focus" else "Paused"}  /  ${left(focus.remaining(t))}" else "Start Focus"){go(if(focus==null)"Focus" else "Session")}
        Explain("Focus","Check In","Pass","Hold","Evidence")
        PlanSummary()
        s.passes.forEach{p->Panel {
            Tag("Pass  /  ${label(p.pkg)}")
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                ProgressRing((p.remaining(t)).toFloat()/(p.minutes*MIN),fg)
                Flap(left(p.remaining(t)),26,fg)
            }
            Copy(if(p.frozen!=null)"Paused · resumes in ${label(p.pkg)}" else "${p.minutes} min · Until ${clock(p.until)}")
            if(focus?.blocks(p.pkg,t)==true && p.began<focus.began) Copy("Focus takes priority.")
            Wide("End Pass",false){Store.edit{it.copy(passes=it.passes-p)}}
        }}
        Panel(click={go("Insights")}) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                Px("$streak-day streak",21,bold=true)
                Tag("Insights")
            }
            Copy(phrases[day(t).dayOfYear%phrases.size],color=fg,size=15)
        }
        if(rules.isNotEmpty()){
            Tag("Daily limits")
            rules.forEach{LimitRow(it,true)}
        }
        if(!s.emergency.active(t))EmergencyCard()
        if(totals.isNotEmpty()){
            Tag("On screen")
            UsageList(totals)
        }
    }
}
@Composable fun UsageList(totals:Map<String,Long>) {
    var more by remember{mutableStateOf(false)}
    val items=totals.entries.sortedByDescending{it.value}
    Panel {
        items.take(if(more)Int.MAX_VALUE else 5).forEach{(pkg,time)->
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                if(pkg!="to.kryo.hold")AppBadge(pkg,30) else Mark(Modifier.width(40.dp),false)
                Copy(if(pkg=="to.kryo.hold")"HOLD//" else label(pkg),Modifier.weight(1f),fg,15)
                Px(span(time),18)
            }
        }
        if(items.size>5)Wide(if(more)"Show less" else "All apps",false){more=!more}
    }
}
@Composable fun Insights() {
    val s=Store.s
    val t=LocalTimeNow.current
    var period by rememberSaveable{mutableStateOf("Week")}
    var records by rememberSaveable{mutableIntStateOf(12)}
    val today=day(t)
    val since=when(period){
        "Week"->today.minusDays(6)
        "Month"->today.minusDays(29)
        "Year"->today.withDayOfMonth(1).minusMonths(11)
        else ->(s.usage.keys.map{LocalDate.parse(it)}+s.events.map{day(it.time)}+today).min()
    }
    val days=s.usage.entries.filter{LocalDate.parse(it.key) in since..today}
    val log=s.events.filter{day(it.time) in since..today}
    val byPkg=days.flatMap{it.value.entries}.groupBy{it.key}.mapValues{it.value.sumOf{p->p.value}}
    val months=period=="Year" || period=="All"
    val count=if(months) java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(since),YearMonth.from(today)).toInt()+1 else if(period=="Week")7 else 30
    val bucket=max(1,ceil(count/30.0).toInt())
    val heights=LongArray((count+bucket-1)/bucket)
    for((key,values)in days){
        val d=LocalDate.parse(key)
        val index=if(months) java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(since),YearMonth.from(d)).toInt() else (d.toEpochDay()-since.toEpochDay()).toInt()
        heights[index/bucket]+=values.values.sum()
    }
    val max=heights.maxOrNull()?.coerceAtLeast(1L)?:1L
    var picked by remember(period){mutableIntStateOf(heights.lastIndex)}
    val checks=log.filter{it.result=="Pass"||it.result=="Hold"}
    Form {
        Head("Insights")
        PlanSummary(true)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            listOf("Week","Month","Year","All").forEach{option->
                Action(option,Modifier.weight(1f),period==option,small=true){period=option}
            }
        }
        Panel {
            Tag("On screen   /   ${if(months) "Monthly" else "Daily"}")
            CountTotal(byPkg.values.sum(),period,40)
            Row(Modifier.fillMaxWidth().height(124.dp),horizontalArrangement=Arrangement.spacedBy(if(heights.size<=12)6.dp else 3.dp),verticalAlignment=Alignment.Bottom) {
                heights.forEachIndexed{i,v->
                    Box(Modifier.weight(1f).fillMaxHeight().clickable{picked=i},contentAlignment=Alignment.BottomCenter) {
                        DitherBar(i,v.toFloat()/max,period,i==picked,v>0)
                    }
                }
            }
            val index=picked.coerceIn(0,heights.lastIndex)
            val date=if(months)since.plusMonths((index*bucket).toLong()) else since.plusDays(index.toLong())
            val tag=date.format(DateTimeFormatter.ofPattern(if(months)"MMM yyyy" else "EEE d MMM",Locale.US))
            Copy("$tag${if(bucket>1)" · $bucket months" else ""}   /   ${span(heights[index])} · Tap a bar",color=fg)
            if(days.isEmpty())EmptySignal(FieldType.Static,"No recorded usage in this period.")
        }
        Panel {
            listOf("Check Ins" to checks.count{!it.appeal},"Passes" to checks.count{it.result=="Pass"},"Holds" to checks.count{it.result=="Hold"},"Sessions" to log.count{it.result=="Focus started"},"Emergency starts" to log.count{it.result=="Emergency started"}).forEach{(k,v)->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Copy(k,color=fg,size=15);CountValue(v,period)}
            }
            Px("${s.streak(t)}-day streak",24,bold=true)
            StreakDots(s.streak(t))
            Copy("Consecutive days with a Hold or a completed Focus session, including today or ending yesterday.")
        }
        if(byPkg.isNotEmpty())UsageList(byPkg)
        Tag("History")
        if(log.isEmpty())EmptySignal(FieldType.Fragments,"Your first Check In or session will appear here.")
        log.asReversed().take(records).forEachIndexed{i,event->
            Panel(Modifier.arrive(event.time,i)) {
                Tag(stamp(event.time)+"  /  "+event.result)
                if(event.pkg.isNotBlank())Px(label(event.pkg)+" · "+span(event.minutes*MIN),20,bold=true)
                if(event.reason.isNotEmpty())Copy((if(event.appeal)"Appeal · " else "")+event.reason,color=fg)
                if(event.reply.isNotEmpty())Copy(event.reply)
                if(event.source.isNotEmpty())Copy("${event.style} · ${event.strict}/5 · ${event.source}",size=12)
            }
        }
        if(log.size>records)Wide("Older entries",false){records+=20}
    }
}
