package to.kryo.hold

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class DomainTest {
    private val t=LocalDate.of(2026,1,25).atTime(12,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val apps=setOf("one","two")
    private val l=Limit("shared","Together",apps,30)
    private val profile=Profile(style="Witty",strict=3)
    private val base=State(ready=true,disclosure=true,profile=profile,limits=listOf(l))
    private fun ask(r:String,level:Int=3) = Rules.judge(ReasonContext(profile.copy(strict=level),r))
    @Test fun clearReasonGetsPass(){assertTrue(ask("Reply to my friend and leave").pass)}
    @Test fun boredomIsHeld(){assertFalse(ask("just scrolling because I am bored",1).pass)}
    @Test fun longReasonGetsTime(){assertEquals(150,ask("Attend my class for 2 hours and 30 minutes").minutes)}
    @Test fun thresholdDependsOnStrictness(){
        assertTrue(ask("reply",1).pass)
        assertFalse(ask("reply",5).pass)
    }
    @Test fun implicitDurationScales(){
        val text="video call with my mother"
        assertTrue(ask(text,1).minutes>ask(text,5).minutes)
    }
    @Test fun noTimeOnHold(){assertEquals(0,ask("idk").minutes)}
    @Test fun specificMinute(){assertEquals(1,ask("Reply to my friend for 1 minute").minutes)}
    @Test fun historyLateNightAndOverageChangeScore(){
        val c=ReasonContext(profile,"reply to a message")
        assertTrue(Rules.score(c)>Rules.score(c.copy(hour=1,over=120,prior=7)))
    }
    @Test fun goalsAffectScore(){
        val c=ReasonContext(profile,"finish the dissertation")
        assertTrue(Rules.score(c.copy(profile=profile.copy(goals="submit dissertation")))>Rules.score(c))
    }
    @Test fun totalsOnlyIncludeGroup(){assertEquals(18*MIN,l.used(mapOf("one" to 10*MIN,"two" to 8*MIN,"other" to 99*MIN)))}
    @Test fun exactGroupBoundary(){
        val values=mapOf("one" to 16*MIN,"two" to 14*MIN)
        assertEquals(l,base.block("two",t,values)?.limit)
        assertNull(base.block("other",t,values))
        assertNull(base.block("one",t,values+("two" to 14*MIN-1)))
    }
    @Test fun midnightStartsFresh(){
        val s=base.copy(usage=mapOf(day(t).toString() to mapOf("one" to 34*MIN)))
        assertNotNull(s.block("two",t))
        assertNull(s.block("two",start(day(t).plusDays(1))))
    }
    @Test fun scheduleBoundaries(){
        val schedule=Schedule(from=540,to=1020,days=setOf(1))
        val monday=local(t).plusDays(1)
        assertTrue(schedule.active(monday.withHour(9)))
        assertFalse(schedule.active(monday.withHour(17)))
        assertFalse(schedule.active(monday.plusDays(1)))
    }
    @Test fun overnightBelongsToStartDay(){
        val sunday=Schedule(from=22*60,to=7*60,days=setOf(7))
        assertTrue(sunday.active(local(t).withHour(22)))
        assertTrue(sunday.active(local(t).plusDays(1).withHour(6)))
        assertFalse(sunday.active(local(t).plusDays(1).withHour(7)))
        assertFalse(sunday.active(local(t).withHour(6)))
    }
    @Test fun sharedPassExpiresExactly(){
        val s=base.copy(passes=listOf(Access("one",apps,t,t+MIN,1)))
        val values=mapOf("one" to 30*MIN)
        assertNull(s.block("two",t+MIN-1,values))
        assertNotNull(s.block("two",t+MIN,values))
        assertTrue(s.tick(t+MIN).passes.isEmpty())
    }
    @Test fun cooldownEscalatesPerAppAndDay(){
        val s=base.log(Entry(t,"one",result="Hold")).log(Entry(t,"one",result="Hold",appeal=true))
        assertEquals(5,base.cooldownMinutes("one",t))
        assertEquals(10,s.cooldownMinutes("one",t))
        assertEquals(5,s.cooldownMinutes("two",t))
        assertEquals(5,s.cooldownMinutes("one",t+DAY))
    }
    @Test fun holdExpiresAndIsPerPackage(){
        val s=base.copy(holds=listOf(Cooldown("one",t,t+5*MIN)))
        assertNotNull(s.block("one",t+5*MIN-1)?.hold)
        assertNull(s.block("two",t))
        assertNull(s.block("one",t+5*MIN))
    }
    @Test fun emergencyPausesResumesAndRenews(){
        val a=Emergency().toggle(t)
        val p=a.toggle(t+MIN)
        assertEquals("Paused",p.label(t+4*MIN))
        assertEquals(DAY-MIN,p.balance(t+4*MIN))
        val r=p.toggle(t+5*MIN)
        assertEquals(0L,r.balance(t+DAY+4*MIN))
        assertFalse(r.toggle(t+DAY+5*MIN).active(t+DAY+6*MIN))
        assertEquals(DAY,r.balance(start(LocalDate.of(2026,2,1))))
    }
    @Test fun focusAndEmergencyPriority(){
        val s=base.copy(focus=Focus(Setup(apps=apps),t,t+25*MIN),passes=listOf(Access("one",apps,t-1,t+MIN,1)))
        assertNotNull(s.block("one",t))
        assertNull(s.emergencyToggle(t).block("one",t))
        assertNull(s.copy(focus=s.focus!!.copy(paused=MIN)).block("one",t))
        assertNull(s.copy(passes=listOf(Access("one",apps,t,t+MIN,1))).block("one",t))
    }
    @Test fun pomodoroSurvivesProcessGap(){
        val f=Focus(Setup(apps=apps,rounds=3),t,t+25*MIN)
        assertTrue(f.advance(t+25*MIN)!!.resting)
        assertEquals(3,f.advance(t+60*MIN)!!.round)
        assertNull(f.advance(t+85*MIN))
        assertFalse(f.blocks("one",t+27*MIN))
    }
    @Test fun clockAdjustmentPreservesBalance(){
        val s=base.emergencyToggle(t).copy(passes=listOf(Access("one",apps,t,t+MIN,1)))
        assertEquals(DAY-500,s.shift(8000).emergency.balance(t+8500))
        assertEquals(t+MIN+8000,s.shift(8000).passes.first().until)
    }
    @Test fun backupRoundTrip(){
        val s=base.log(Entry(t,"one","check tickets","Pass",1))
        assertEquals(s.copy(disclosure=false),validateBackup(com.google.gson.Gson().toJson(s)))
    }
    @Test fun rejectInvalidBackup(){assertTrue(runCatching{validateBackup("""{"version":1,"profile":null}""")}.isFailure)}
    @Test fun cloudContract(){
        assertTrue(Brain.parse("""{"decision":"pass","minutes":135,"reply":"Done"}""").pass)
        listOf("""{"decision":"PASS","minutes":1,"reply":"Done"}""","""{"decision":"hold","minutes":1,"reply":"Done"}""","""{"decision":"pass","minutes":"3","reply":"Done"}""","""{"decision":"pass","minutes":0,"reply":"Done"}""","plain text").forEach{assertTrue(runCatching{Brain.parse(it)}.isFailure)}
    }
    @Test fun endpointsRequireHttps(){
        assertFalse(validEndpoint("http://insecure.example/chat"))
        assertFalse(validEndpoint("https://name@proxy.example/chat"))
        assertTrue(validEndpoint("https://api.example.com/v1/chat/completions"))
    }
}
