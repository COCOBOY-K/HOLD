package to.kryo.hold

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.*

private fun iso(d:Long)=LocalDate.ofEpochDay(d).toString()
private fun replacePlan(p:Taper)=Store.edit{s->s.copy(plans=s.plans.map{if(it.key==p.key)p else it})}
private fun estimate(p:Taper,d:Long):String{
    val next=p.stages.firstOrNull{it.date>d}?:return "Target reached · ${p.target}m/day"
    return "Next ${next.cap}m on ${iso(next.date)} · Target ${p.target}m on ${iso(p.stages.last().date)}"
}
@Composable private fun Projection(p:Taper,d:Long){
    var expanded by remember{mutableStateOf(false)}
    val upcoming=listOf(Stage(d,p.cap(d)))+p.stages.filter{it.date>d}
    val shown=if(expanded || upcoming.size<=5)upcoming else upcoming.take(4)+upcoming.last()
    shown.forEachIndexed{i,row->
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Copy(if(i==0)"Today" else iso(row.date),Modifier.width(90.dp),size=12)
            val width=(row.cap*13/p.baseline.coerceAtLeast(1)).coerceIn(1,13)
            Px("#".repeat(width),14,modifier=Modifier.weight(1f))
            Px("${row.cap}m",15)
        }
    }
    if(upcoming.size>5)Action(if(expanded)"Show fewer" else "All ${upcoming.size} steps",primary=false,small=true){expanded=!expanded}
    Copy(estimate(p,d))
    if(p.deadline>0 && p.stages.last().date>p.deadline)Copy("That date is too soon. The 20% weekly cap moves the target to ${iso(p.stages.last().date)}.")
}
@Composable fun GuidanceFor(pkg:String){
    val s=Store.s
    val d=day(LocalTimeNow.current).toEpochDay()
    s.plans.firstOrNull{pkg in it.apps}?.let{Copy(it.line(s,d),size=13)}
}
@Composable fun PlanSummary(insights:Boolean=false){
    val s=Store.s
    val d=day(LocalTimeNow.current).toEpochDay()
    s.plans.forEach{p->
        Panel(click={go("Plans")}){
            Tag(if(p.paused!=null)"Paused" else if(p.baseline==0)"Measuring" else "Gradual  /  ${p.cap(d)}m daily")
            Px(p.title,21,bold=true)
            Copy(p.line(s,d),color=fg)
            if(p.baseline>0){
                if(p.paused==null)Copy("${estimate(p,d)}")
                if(insights)PlanHistory(p,s,d)
            }
        }
    }
}
@Composable private fun PlanHistory(p:Taper,s:State,d:Long){
    val begin=p.stages.firstOrNull()?.date?:return
    val rows=remember(p,s.usage,d){
        s.usage.keys.map{LocalDate.parse(it).toEpochDay()}.filter{it in begin until d && p.activeCap(it)>0}.sorted()
            .map{Triple(it,p.activeCap(it)*MIN,p.usage(s,it)!!)}
    }
    if(rows.isEmpty()){Copy("Your first full day hasn’t clocked out yet.");return}
    val delta=rows.sumOf{p.baseline*MIN-it.third}
    Tag("${span(abs(delta))} ${if(delta>=0)"saved" else "over baseline"}")
    Copy("Daily averages · limit / actual · completed days")
    val groups=rows.groupBy{(it.first-begin)/7}.entries.toList()
    var all by remember{mutableStateOf(false)}
    for((week,values) in if(all)groups else groups.takeLast(4)){
        Copy("${iso(begin+week*7)}   ${span(values.sumOf{it.second}/values.size)} / ${span(values.sumOf{it.third}/values.size)}   · ${values.size}d",color=fg)
    }
    if(groups.size>4)Action(if(all)"Recent" else "All weeks",primary=false,small=true){all=!all}
}
@Composable fun Plans(){
    val s=Store.s
    val today=day(LocalTimeNow.current)
    val d=today.toEpochDay()
    var adding by rememberSaveable{mutableStateOf(s.plans.isEmpty())}
    var remove by remember{mutableStateOf<Taper?>(null)}
    LaunchedEffect(today){WeekData.load(true)}
    Form{
        Head("Gradual decrease",::previous)
        if(!usagePermission(Store.app)){
            Copy("Usage Access is off. Telly can’t measure progress.")
            Wide("Permissions",false){go("Permissions")}
        }
        Copy("A plan replaces a limit for the same apps while active. Other overlapping limits still apply. Pause or remove it to restore the usual limits.")
        s.plans.forEach{p->key(p.key){
            Panel{
                Tag(if(p.paused!=null)"Paused" else if(p.baseline==0)"Measuring" else "Active · ${p.baseline}m baseline")
                Px(p.title,22,bold=true)
                Faces(p.apps)
                Copy(p.line(s,d))
                Copy("Goal ${p.goal}m · Floor ${p.floor}m · "+if(p.pace==0)"Deadline ${iso(p.deadline)}" else "−${p.pace}% per week")
                if(p.baseline==0){
                    val days=p.measured(s,d)
                    val value=p.average(s,days)
                    if(days.size==3 && value!=null){
                        if(value<=p.target)Copy("Already below target. No need to add time.")
                        else{
                            val preview=p.schedule(d,value)
                            Projection(preview,d)
                            Wide("Approve ${value}m starting limit"){replacePlan(preview)}
                        }
                    }else Copy("Collecting three full days from tomorrow. You’ll approve the limit first.")
                }else if(p.paused!=null){
                    Copy(estimate(p.restart(d),d))
                    Wide("Resume at ${p.cap(p.paused)}m"){replacePlan(p.restart(d))}
                }else{
                    Projection(p,d)
                    val offer=p.offer(s,d)
                    if(offer=="slow"){
                        if(p.pace!=5)Wide("Approve gentle pace · −5%"){replacePlan(p.change(d,5))}
                        Wide("Hold this step one more week",false){replacePlan(p.change(d,p.pace,true))}
                    }
                    if(offer=="fast"){
                        val faster=if(p.pace==5)10 else 20
                        Wide("Approve faster pace · −$faster%"){replacePlan(p.change(d,faster))}
                    }
                    Wide("Pause plan",false){replacePlan(p.halt(d))}
                }
                Action("Remove plan",primary=false,small=true){remove=p}
            }
        }}
        if(!adding)Wide("+ New plan"){adding=true}
        else NewPlan(s,d){plan->
            if(plan!=null)Store.edit{it.copy(plans=it.plans+plan)}
            adding=false
        }
    }
    remove?.let{p->Confirm("Remove this plan?","Your regular limits will apply again. Usage history stays.","Remove",{remove=null}){
        Store.edit{s0->s0.copy(plans=s0.plans.filterNot{it.key==p.key})}
        remove=null
    }}
}
@Composable private fun NewPlan(s:State,d:Long,save:(Taper?)->Unit){
    var names by rememberSaveable{mutableStateOf(emptyArray<String>())}
    val apps=names.toSet()
    var goal by rememberSaveable{mutableStateOf("45")}
    var floor by rememberSaveable{mutableStateOf("15")}
    var speed by rememberSaveable{mutableStateOf("Steady")}
    var date by rememberSaveable{mutableStateOf(iso(d+84))}
    val pace=when(speed){"Gentle"->5;"Steady"->10;"Fast"->20;else->0}
    val deadline=if(pace>0)0L else runCatching{LocalDate.parse(date).toEpochDay()}.getOrDefault(0)
    AppPicker(apps){names=it.toTypedArray()}
    Panel{
        Field(goal,"Goal · minutes per day",number=true,max=4){goal=it}
        Field(floor,"Minimum · minutes per day",number=true,max=4){floor=it}
        Chips(listOf("Gentle","Steady","Fast","Deadline"),{speed==it}){speed=it}
        if(pace==0)Field(date,"Target date · YYYY-MM-DD",max=10){date=it}
        Copy(if(pace==0)"Weekly steps are capped at 20%. The final date can move." else "Reduce the current step by $pace% each week, rounded to minutes.")
        val title=s.limits.find{it.apps==apps}?.title?:apps.joinToString(" + "){label(it)}.take(80)
        val p=Taper(title=title,apps=apps,goal=goal.toIntOrNull()?:0,floor=floor.toIntOrNull()?:0,pace=pace,deadline=deadline,created=d)
        val base=p.average(s,(7L downTo 1L).map{d-it})
        when{
            apps.isEmpty()->Copy("Choose an app or group.")
            s.plans.any{it.apps.any{pkg->pkg in apps}}->Copy("One plan per app. Remove the overlapping plan first.")
            p.goal !in 1..1440 || p.floor !in 1..1440->Copy("Use 1–1,440 minutes.")
            pace==0 && deadline !in (d+7)..(d+730)->Copy("Choose a date between a week and two years away.")
            !usagePermission(Store.app)->Copy("Enable Usage Access first.")
            WeekData.loading->Copy("Checking the last seven days…")
            base==null->{
                Copy("Less than seven complete days. Measure for three full days first. No limits will change.")
                Wide("Start measuring"){save(p)}
            }
            base<=p.target->Copy("Your average is ${base}m. Already at or below your target or floor.")
            else->{
                val preview=p.schedule(d,base)
                Copy("Seven complete days · ${base}m per day. First step today, then weekly.")
                Projection(preview,d)
                Wide("Approve this plan"){save(preview)}
            }
        }
        Wide("Cancel",false){save(null)}
    }
}
