package to.kryo.hold

import java.time.LocalDate
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters

data class Recap(val end:LocalDate,val count:Int,val used:Long,val previous:Long?,val saved:Long,val worst:String?,val best:LocalDate?,val passes:Int,val holds:Int,val early:Int,val bank:Long,val plans:List<String>){
    val verdict get()=when{
        count==0->"I need a recorded day first."
        early>0->"You knew when to leave. Keep that."
        count==7 && previous!=null && used<previous->"Less screen time. What got the extra room?"
        holds>passes->"Next week, decide before you open."
        else->"One task at a time. Then out."
    }
}
fun State.week(t:Long):Recap{
    val end=day(t).with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
    fun rows(offset:Long)=(0L..6L).mapNotNull{n->
        val date=end.minusDays(n+offset)
        usage[date.toString()]?.takeIf{it.isNotEmpty()}?.let{date to it}
    }
    val days=rows(0)
    val previous=rows(7)
    val eventsThisWeek=events.filter{day(it.time) in end.minusDays(6)..end}
    val saved=eventsThisWeek.filter{it.result=="Finished early"}
    val apps=days.flatMap{it.second.entries}.groupBy{it.key}.mapValues{it.value.sumOf{v->v.value}}
    return Recap(end,days.size,apps.values.sum(),previous.takeIf{it.size==7}?.sumOf{it.second.values.sum()},
        saved.sumOf{it.amount},apps.maxByOrNull{it.value}?.key,days.minByOrNull{it.second.values.sum()}?.first,
        eventsThisWeek.count{it.result=="Pass"},eventsThisWeek.count{it.result=="Hold"},saved.size,bank(t),
        plans.filter{it.created<=end.toEpochDay()}.map{
            val cap=it.activeCap(end.toEpochDay())
            it.title+" / "+if(cap>0)"${it.baseline}m to ${cap}m, goal ${it.target}m" else "Paused or measuring"
        })
}
fun Focus.coachAt(t:Long)=!resting && paused==null && remaining(t) in (plan.minutes*MIN/2-5999)..(plan.minutes*MIN/2)
fun coaching(style:String)=when(style){
    "Blunt"->"Halfway. Stay put."
    "Gentle"->"Halfway. Loosen your shoulders."
    "Playful"->"Halfway! Second level unlocked."
    "Witty"->"Halfway. The feed can wait another half."
    "Encouraging"->"Halfway. You’ve got this."
    "Reflective"->"Halfway. What deserves the rest?"
    "Sceptical"->"Halfway. Still on task?"
    else->"Halfway. Keep going."
}
