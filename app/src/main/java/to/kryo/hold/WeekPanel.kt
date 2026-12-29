package to.kryo.hold

import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp

@Composable fun PassOptions(){
    val s=Store.s
    Panel{
        Tag("Check In")
        Copy(bankTerms)
        val t=LocalTimeNow.current
        s.wallet.filter{it.expires>t}.minByOrNull{it.expires}?.let{Copy("Next expiry / ${left(it.value)} on ${stamp(it.expires)}")}
        Copy("During night hours I ask for a stronger reason and give shorter Passes.")
        var start by remember{mutableStateOf(hhmm(s.nightStart))}
        var end by remember{mutableStateOf(hhmm(s.nightEnd))}
        Field(start,"Night starts · HH:mm",max=5){start=it}
        Field(end,"Night ends · HH:mm",max=5){end=it}
        val a=two(start)
        val b=two(end)
        if(a==null || b==null || a==b)Copy("Choose two different 24-hour times.")
        else if(a!=s.nightStart || b!=s.nightEnd)Wide("Save night hours"){Store.edit{it.copy(nightStart=a,nightEnd=b)}}
        SwitchRow("Halfway Focus coaching",s.coach){v->Store.edit{it.copy(coach=v)}}
    }
}

@Composable fun WeeklyCard(full:Boolean){
    val s=Store.s
    val t=LocalTimeNow.current
    val day=day(t)
    LaunchedEffect(day){WeekData.load()}
    val week=remember(day,s.usage,s.events,s.wallet,s.plans,s.bank(t)){s.week(t)}
    Panel{
        Tag("Sunday recap  /  ${week.end}")
        Px(week.verdict,21,bold=true)
        if(week.count==0)Copy("Nothing recorded for this week. I’ll have another look on Sunday.")
        else{
            val last=week.previous?.let{span(it)}?:"incomplete"
            Copy("${span(week.used)} on screen across ${week.count} recorded ${if(week.count==1)"day" else "days"}. Previous week / $last.")
            Copy("${span(week.saved)} saved by ending early · ${week.early} early finishes")
            if(full || day.dayOfWeek.value==7){
                Copy("Worst app / ${week.worst?.let{label(it)}?:"—"}\nLightest day / ${week.best}\n${week.passes} Passes · ${week.holds} Holds\nBank now / ${left(week.bank)}")
                Copy(if(week.plans.isEmpty())"No decrease plans this week." else week.plans.joinToString("\n"))
            }
        }
        if(!full)Wide("View Insights",false){go("Insights")}
    }
}
