package to.kryo.hold

import java.time.LocalDate
import kotlin.math.*

data class Stage(val date:Long=0,val cap:Int=0)
data class Taper(
    val key:String=id(),val title:String="",val apps:Set<String> = emptySet(),
    val goal:Int=45,val floor:Int=15,val pace:Int=10,val deadline:Long=0,
    val created:Long=0,val baseline:Int=0,val stages:List<Stage> = emptyList(),
    val paused:Long?=null,val adjusted:Long=0
){
    val target get()=max(goal,floor)
    fun valid()=title.length in 1..100 && key.isNotBlank() && goal in 1..1440 && floor in 1..1440 &&
        pace in setOf(0,5,10,20) && created in 1..50000 && deadline in 0..51000 && baseline in 0..1440 &&
        (paused==null || paused in created..50000) && stages.size<=5000 && stages.all{it.date in created..60000 && (it.cap==0 || it.cap in target..1440)} &&
        stages.zipWithNext().all{it.first.date<it.second.date}
    fun cap(d:Long)=stages.lastOrNull{it.date<=d}?.cap?:0
    fun measured(s:State,d:Long):List<Long> = s.usage.keys.map{LocalDate.parse(it).toEpochDay()}.filter{it>created && it<d}.sorted().take(3)
    fun schedule(from:Long,base:Int,wait:Int=7):Taper{
        var cap=max(base,target)
        val out=stages.filter{it.date<from}.toMutableList()
        out.add(Stage(from,cap))
        var due=from+wait
        while(cap>target){
            val reduction=if(pace>0) (cap*pace/100.0).roundToInt().coerceAtLeast(1)
            else ceil((cap-target).toDouble()/max(1L,(deadline-due)/7+1)).toInt()
            cap=max(target,cap-min(reduction,max(1,cap/5)))
            out.add(Stage(due,cap))
            due+=7
        }
        return copy(stages=out,baseline=if(baseline==0)base else baseline,paused=null)
    }
    fun change(d:Long,speed:Int,delay:Boolean=false):Taper{
        val wait=((stages.firstOrNull{it.date>d}?.date?:d+7)-d).toInt().coerceAtLeast(1)
        return copy(pace=speed,adjusted=d,deadline=if(delay && deadline>0)deadline+7 else 0).schedule(d,cap(d),wait+if(delay)7 else 0)
    }
    fun usage(s:State,d:Long):Long?{
        val values=s.usage[LocalDate.ofEpochDay(d).toString()]?:return null
        return apps.sumOf{values[it]?:0L}
    }
    fun consecutive(s:State,d:Long,kind:String="under"):Int{
        var n=0
        var date=d-1
        while(date>=created){
            val max=activeCap(date)
            if(max<=0)break
            val used=usage(s,date)?:break
            val ok=when(kind){"miss"->used>max*MIN;"easy"->used<=max*MIN*.75;else->used<=max*MIN}
            if(!ok)break
            n++;date--
        }
        return n
    }
    fun offer(s:State,d:Long):String{
        if(paused!=null || cap(d)<=target || d-adjusted<3)return ""
        if(consecutive(s,d,"miss")>=3)return "slow"
        if(d-adjusted>=7 && pace!=20 && consecutive(s,d,"easy")>=7)return "fast"
        return ""
    }
    fun line(s:State,d:Long):String{
        if(paused!=null)return "Paused. The regular limits are back on duty."
        if(baseline==0)return if(measured(s,d).size==3)"Measured. Review your starting limit." else "Measuring · ${measured(s,d).size} of 3 full days. No limit changes."
        when(offer(s,d)){
            "slow"->return "Three days over. Want an extra week?"
            "fast"->return "A week with room to spare. Pick up the pace?"
        }
        val yesterday=usage(s,d-1)
        if(yesterday!=null && cap(d-1)>0){
            val delta=cap(d-1)*MIN-yesterday
            if(delta==0L)return "Right on yesterday’s limit. Quite precise."
            return "${span(abs(delta))} ${if(delta>0)"under" else "over"} yesterday. ${if(delta>0)"Keep going." else "Today’s a fresh clock."}"
        }
        return "${cap(d)}m today. One step at a time."
    }
}

fun Taper.halt(d:Long)=copy(paused=d,adjusted=d)
fun Taper.restart(d:Long):Taper{
    val stop=paused?:return this
    if(stop>=d)return copy(paused=null)
    return copy(stages=stages.filter{it.date<stop}+Stage(stop,0)+Stage(d,cap(stop))+
        stages.filter{it.date>stop}.map{it.copy(date=it.date+d-stop)},paused=null,adjusted=d)
}
fun Taper.activeCap(d:Long)=if(paused!=null && d>=paused)0 else cap(d)
fun Taper.average(s:State,days:List<Long>):Int?{
    if(days.isEmpty())return null
    val values=days.map{usage(s,it)?:return null}
    return ceil(values.average()/MIN).toInt().coerceAtMost(1440)
}
fun State.effective(t:Long):List<Limit>{
    if(plans.isEmpty())return limits
    val d=day(t).toEpochDay()
    val dynamic=plans.mapNotNull{p->p.activeCap(d).takeIf{it>0}?.let{Limit(p.key,p.title,p.apps,it)}}
    return limits.filter{l->dynamic.none{it.apps==l.apps}}+dynamic
}
