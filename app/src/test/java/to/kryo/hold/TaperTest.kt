package to.kryo.hold

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.*

class TaperTest{
    val d=LocalDate.of(2026,1,1).toEpochDay()
    val group=setOf("a","b")
    val seed=Taper(title="Feed",created=d,apps=group)
    val plan=seed.schedule(d,120)
    fun at(day:Long)=start(LocalDate.ofEpochDay(day))+60000
    fun samples(days:LongRange,m:Int)=State(ready=true,disclosure=true,plans=listOf(plan),usage=days.associate{LocalDate.ofEpochDay(it).toString() to mapOf("a" to m*MIN,"b" to 10*MIN)})
    @Test fun baseline(){
        val s=samples(d-7 until d,110)
        assertEquals(120,seed.average(s,(d-7 until d).toList()))
        assertNull(seed.average(s,(d-8 until d).toList()))
        assertTrue(plan.valid())
    }
    @Test fun measurement(){
        val s=samples(d..d+3,45).copy(plans=listOf(seed))
        assertEquals(listOf(d+1,d+2,d+3),seed.measured(s,d+4))
        assertNull(s.block("b",at(d+1),mapOf("a" to DAY)))
    }
    @Test fun gradual(){
        assertEquals(120,plan.cap(d+6))
        assertEquals(108,plan.cap(d+7))
        assertEquals(97,plan.cap(d+14))
        assertEquals(45,plan.cap(d+700))
        assertEquals(60,seed.copy(floor=60).schedule(d,120).cap(d+700))
    }
    @Test fun deadline(){
        val p=seed.copy(deadline=d+7,pace=0).schedule(d,120)
        assertEquals(96,p.cap(d+7))
        assertTrue(p.stages.last().date>d+7)
        assertEquals(45,seed.copy(deadline=d+70,pace=0).schedule(d,120).cap(d+70))
    }
    @Test fun adaptation(){
        val s=samples(d..d+2,130)
        assertEquals("slow",plan.offer(s,d+3))
        assertEquals(108,plan.cap(d+7))
        assertEquals(120,plan.change(d+3,10,true).cap(d+7))
        assertEquals(114,plan.change(d+3,5).cap(d+7))
        val light=samples(d..d+6,30)
        assertEquals("fast",plan.offer(light,d+7))
        assertEquals(7,plan.consecutive(light,d+7))
    }
    @Test fun groupsAndPause(){
        val s=samples(d..d+5,120).copy(limits=listOf(Limit("old","Old",group,180)))
        assertEquals(plan.key,s.block("b",at(d))?.limit?.key)
        val paused=plan.halt(d+1)
        assertNull(s.copy(plans=listOf(paused)).block("a",at(d+2)))
        val resumed=paused.restart(d+5)
        assertEquals(0,resumed.cap(d+3))
        assertEquals(120,resumed.cap(d+7))
        assertEquals(108,resumed.cap(d+11))
        assertNull(s.emergencyToggle(at(d)).block("a",at(d)))
        assertNull(s.copy(passes=listOf(Access("b",setOf("b"),at(d),at(d)+MIN,1,true))).block("b",at(d)))
    }
    @Test fun sorting(){
        val list=listOf(Launchable("b","Beta",null),Launchable("a","Alpha",null),Launchable("c","Charlie",null))
        fun order(by:String)=ranked(list,by,mapOf("a" to 6L,"b" to 6L),mapOf("b" to 2L),mapOf("c" to 1L)).first().pkg
        assertEquals("b",order("Most used"))
        assertEquals("a",order("A–Z"))
        assertEquals("c",order("Recent"))
    }
}
