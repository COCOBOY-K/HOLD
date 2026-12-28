package to.kryo.hold

import android.app.usage.*
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import java.time.LocalDate

data class History(val recent:Map<String,Long> = emptyMap(),val available:Boolean=false)
object WeekData{
    var status by mutableStateOf(History())
    var loading by mutableStateOf(false)
    private var last=0L
    fun load(force:Boolean=false){
        val c=Store.app
        val t=now()
        if(!usagePermission(c)){status=History();return}
        if(loading || !force && t-last in 0..59999)return
        val allowed=Store.installed.map{it.pkg}.toSet()+Store.s.apps()+c.packageName
        if(allowed.size<2)return
        val revision=Store.revision
        val today=day(t)
        val since=Store.s.since
        loading=true
        Store.scope.launch{
            try{
                val days=mutableMapOf<String,Map<String,Long>>()
                val latest=mutableMapOf<String,Long>()
                withContext(Dispatchers.IO){
                    val manager=c.getSystemService(UsageStatsManager::class.java)
                    val from=maxOf(start(today.minusDays(7)),since)
                    val stats=manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY,from,t).orEmpty()
                    for(row in stats)if(row.packageName in allowed && row.lastTimeUsed in from..t)
                        latest[row.packageName]=maxOf(latest[row.packageName]?:0L,row.lastTimeUsed)
                    for(back in 7 downTo 0){
                        val d=today.minusDays(back.toLong())
                        val first=start(d)
                        val end=minOf(start(d.plusDays(1)),t)
                        if(end<=since)continue
                        val events=Meter.query(c,allowed,maxOf(first,since),end)
                        val daily=stats.filter{it.firstTimeStamp>=first && it.lastTimeStamp<=end && it.firstTimeStamp<end && it.totalTimeInForeground>0}
                        val known=events.isNotEmpty() || daily.isNotEmpty()
                        if(known && (back==0 || first>=since)){
                            days[d.toString()]=if(events.isNotEmpty() || since>first)events else daily.filter{it.packageName in allowed}.groupBy{it.packageName}.mapValues{it.value.sumOf{v->v.totalTimeInForeground}.coerceAtMost(end-first)}
                        }
                    }
                }
                if(revision==Store.revision && usagePermission(c)){
                    val updated=Store.s.usage.toMutableMap()
                    for((d,rows) in days){
                        val numbers=updated[d].orEmpty().toMutableMap()
                        rows.forEach{(pkg,v)->numbers[pkg]=maxOf(numbers[pkg]?:0L,v)}
                        updated[d]=numbers
                    }
                    Store.put(Store.s.copy(usage=updated),false)
                    status=History(latest,true)
                    last=t
                }
            }catch(_:Exception){status=History()}
            finally{loading=false}
        }
    }
}
fun State.weekTotals(today:LocalDate):Map<String,Long>{
    val out=mutableMapOf<String,Long>()
    for(i in 0..6)usage[today.minusDays(i.toLong()).toString()]?.forEach{(key,v)->out[key]=(out[key]?:0L)+v}
    return out
}
fun ranked(list:List<Launchable>,sort:String,week:Map<String,Long>,today:Map<String,Long>,recent:Map<String,Long>)=
    list.sortedWith(compareByDescending<Launchable>{when(sort){"Most used"->week[it.pkg]?:0L;"Recent"->recent[it.pkg]?:0L;else->0L}}
        .thenByDescending{if(sort=="Most used")today[it.pkg]?:0L else 0L}.thenBy{it.label.lowercase()}.thenBy{it.pkg})
