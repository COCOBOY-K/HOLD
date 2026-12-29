package to.kryo.hold

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import com.google.gson.Gson

class PassPolicyTest{
    val t=start(LocalDate.of(2026,1,25))+720*MIN
    val pkg="player"
    val a=Access(pkg,setOf(pkg),t-MIN,t+5*MIN,6,worked=MIN)
    val state=State(ready=true,disclosure=true,profile=Profile(strict=3),passes=listOf(a))
    val pass=Verdict(true,10,"OK")
    val reason="reply to mom about dinner"
    val first=Frame("first",true)
    val other=Frame("other",true)
    val locked=Watch().step(first,0)
    @Test fun migratedDefaults(){
        val s=Gson().fromJson("""{"ready":true,"passes":[{"pkg":"player","minutes":3}],"events":[{"result":"Hold"}]}""",State::class.java)
        assertTrue(s.ready && s.coach)
        assertEquals(Watch(),s.passes.first().watch)
        assertEquals(0L,s.bank(t))
        assertEquals("",s.events.first().receipt)
    }
    @Test fun rewordedYesterday(){
        val s=state.log(Entry(t-DAY,pkg,reason,"Pass"))
        val v=s.review(pkg,"text my mother about dinner",pass,t)
        assertTrue(v.reply.contains("yesterday") && v.minutes<10)
        assertFalse(similar(reason,"finish chemistry homework"))
        assertFalse(s.review(pkg,reason,pass,t+DAY).reply.contains("yesterday"))
    }
    @Test fun newReceipt(){
        val s=state.log(Entry(t-DAY,pkg,reason,"Pass",receipt="old"))
        assertFalse(s.repeatReason(pkg,reason,t,"new"))
        assertTrue(s.repeatReason(pkg,"different",t,"old"))
    }
    @Test fun nightWindow(){
        val s=state.copy(nightStart=22*60,nightEnd=7*60)
        assertFalse(s.atNight(t))
        assertTrue(s.atNight(t+10*60*MIN))
        assertTrue(s.atNight(t-6*60*MIN))
        assertFalse(s.atNight(t-5*60*MIN))
        val v=s.review(pkg,reason,pass,t+11*60*MIN)
        assertTrue(v.minutes<10 && v.reply.contains("night"))
    }
    @Test fun grace(){
        val w=locked.step(other,59999)
        assertFalse(w.over)
        assertTrue(w.step(other,1).over)
        assertEquals(0L,w.step(first,1).away)
    }
    @Test fun twoAds(){
        val w=locked.step(other.copy(ad=true),20000).step(Frame(playing=true),10000).step(Frame("ad2",true,ad=true),30000)
        assertTrue(w.over)
    }
    @Test fun cumulative(){
        val w=locked.step(other,59000).step(first,100).step(other,59000).step(first,100)
        assertFalse(w.over)
        assertTrue(w.step(other,2000).over)
    }
    @Test fun liveAndMissing(){
        assertEquals("",Watch().step(Frame(playing=true),DAY).key)
        assertFalse(locked.step(Frame(playing=true),DAY).over)
    }
    @Test fun pausedDone(){
        val p=first.copy(playing=false,paused=true)
        val w=locked.step(p,29999)
        assertEquals(-1L,w.prompt)
        val ask=w.step(p,1)
        assertEquals(0L,ask.prompt)
        assertFalse(ask.step(p,14999).done)
        assertTrue(ask.step(p,15000).done)
        assertEquals(-1L,ask.keep().step(p,31000).prompt)
        assertEquals(-1L,ask.step(first,1).prompt)
    }
    @Test fun reachedEnd(){
        assertEquals(0L,locked.step(first.copy(ended=true),10).prompt)
    }
    @Test fun idle(){
        val w=Watch().step(Frame(),119999)
        assertEquals(-1L,w.step(Frame(),1,true).prompt)
        assertTrue(w.step(Frame(),1).step(Frame(),15000).done)
    }
    @Test fun capExpiryAndIdempotence(){
        val s=state.copy(wallet=listOf(Deposit(t+DAY,29*MIN))).finish(a,t)
        assertEquals(30*MIN,s.bank(t))
        assertEquals(s,s.finish(a,t))
        assertEquals(MIN,s.bank(t+DAY))
        assertEquals(0L,s.tick(t+7*DAY).bank(t+7*DAY))
        assertEquals(0L,state.finish(a,t,false).bank(t))
    }
    @Test fun bankSpending(){
        val s=state.finish(a,t)
        val v=s.review(pkg,reason,pass,t,requestBank=true)
        assertTrue(v.spend in 1..3)
        assertEquals(0,s.review(pkg,reason,pass,t).spend)
        val paid=s.withdraw(pkg,t,2*MIN)
        assertEquals(3*MIN,paid.bank(t))
        val b=a.copy(borrowed=2*MIN)
        assertEquals(6*MIN,paid.copy(passes=listOf(b)).finish(b,t).bank(t))
        assertEquals(0L,State().emergencyToggle(t).emergencyToggle(t+MIN).bank(t))
    }
    @Test fun creditDecay(){
        val s=state.finish(a,t)
        assertEquals(2,s.credit(t))
        assertEquals(1,s.credit(t+DAY))
        assertEquals(0,s.credit(t+3*DAY))
        assertTrue(s.review(pkg,reason,pass,t).reply.contains("finished early"))
        assertFalse(s.review(pkg,"",Verdict(false,0,"No"),t).pass)
    }
    @Test fun snooze(){
        val s=state.copy(passes=emptyList(),limits=listOf(Limit(apps=setOf(pkg),minutes=1)),usage=mapOf(day(t).toString() to mapOf(pkg to MIN)))
        val used=s.snooze(pkg,t)
        assertNull(used.block(pkg,t+10*MIN-1))
        assertNotNull(used.block(pkg,t+10*MIN))
        assertEquals(used,used.snooze(pkg,t+11*MIN))
        assertTrue(used.review(pkg,reason,pass,t).reply.contains("snooze"))
        assertFalse(s.copy(focus=Focus()).canSnooze(pkg,t))
        assertFalse(s.copy(holds=listOf(Cooldown(pkg,t,t+MIN))).canSnooze(pkg,t))
    }
    @Test fun recap(){
        assertEquals(0,state.week(t).count)
        val s=state.finish(a,t).copy(usage=(0L..13).associate{day(t).minusDays(it).toString() to mapOf(pkg to MIN)}).log(Entry(t,pkg,reason,"Pass"))
        val w=s.week(t)
        assertEquals(7*MIN,w.previous)
        assertEquals(7*MIN,w.used)
        assertEquals(5*MIN,w.saved)
        assertEquals(1,w.passes)
        assertEquals(pkg,w.worst)
        assertEquals(w,s.week(t+DAY))
    }
    @Test fun clockShift(){
        val s=state.finish(a,t).shift(DAY)
        assertEquals(5*MIN,s.bank(t+7*DAY))
        assertEquals(2,s.credit(t+DAY))
    }
    @Test fun coachWindow(){
        val f=Focus(Setup(minutes=10),t,t+10*MIN)
        assertFalse(f.coachAt(t+5*MIN-1))
        assertTrue(f.coachAt(t+5*MIN))
        assertFalse(f.coachAt(t+5*MIN+6000))
        assertFalse(f.copy(resting=true).coachAt(t+5*MIN))
        assertFalse(f.copy(paused=5*MIN).coachAt(t+5*MIN))
    }
    @Test fun widgetInputs(){
        val x=Limit(apps=setOf(pkg),minutes=15)
        val y=Limit(apps=setOf("other"),minutes=10)
        val s=state.copy(passes=listOf(a.copy(pkg="other",frozen=MIN),a),limits=listOf(y,x),usage=mapOf(day(t).toString() to mapOf(pkg to 7*MIN,"other" to MIN)))
        assertEquals(x,s.worstLimit(t))
        assertEquals(a,s.widgetPass(t))
        assertEquals(MIN,s.widgetPass(t+8*MIN)?.frozen)
    }
    @Test fun serializedBreak(){
        val w=locked.step(other,45000)
        val restored=Gson().fromJson(Gson().toJson(a.copy(watch=w,video=true)),Access::class.java)
        assertTrue(restored.watch.step(other,15000).over)
    }
    @Test fun voices(){assertEquals(8,personalities.map(::coaching).distinct().size)}

    @Test fun consecutiveTitles(){
        val w=locked.step(other,5000)
        val third=Frame("third",true)
        assertTrue(w.step(third,5000).over)
        assertFalse(w.step(other,5000).over)
        assertFalse(w.step(first,100).step(third,5000).over)
        assertFalse(w.step(third.copy(ad=true),5000).over)
    }
    @Test fun expiredPassHasNoPayout(){
        val done=state.finish(a,t+5*MIN)
        assertTrue(done.passes.isEmpty())
        assertEquals(0L,done.finish(a,t+5*MIN).bank(t))
        val bad=a.copy(watch=locked.step(other,MIN))
        assertEquals(0L,state.copy(passes=listOf(bad)).finish(bad,t).bank(t))
        val ended=state.finish(a,t)
        assertEquals(ended,ended.finish(a,t))
    }
    @Test fun durationAndMode(){
        val yt=a.copy(pkg="com.google.android.youtube",video=true,worked=0)
        val fit=yt.fitVideo(first.copy(duration=754000),t)
        assertEquals(874000L,fit.remaining(t))
        assertEquals("14:34",left(fit.remaining(t)))
        assertEquals(yt,yt.fitVideo(first,t))
        assertTrue(videoDecision("watch a tutorial","",false))
        assertTrue(videoDecision("sent me this","https://youtu.be/abcdef",false))
        assertFalse(videoDecision("reply to my mom","",true))
        assertFalse(videoDecision("check train times","",false))
    }
    @Test fun requiredPermissions(){
        assertEquals(0,requiredMask(true,true))
        assertEquals(2,requiredMask(true,false))
        assertEquals(1,requiredMask(false,true))
        assertEquals(3,requiredMask(false,false))
    }
    @Test fun vaultRingAndSpend(){
        val s=state.finish(a,t)
        assertEquals(5,ringMinutes(0f,-1f,5))
        assertEquals(3,ringMinutes(0f,1f,5))
        assertNull(s.spendVault(pkg,0,t))
        assertNull(s.spendVault(pkg,6,t))
        val used=s.spendVault(pkg,3,t)!!
        assertEquals(2*MIN,used.bank(t))
        assertEquals(3*MIN,used.passes.single().remaining(t))
        assertNull(used.spendVault(pkg,1,t))
        assertEquals(2*MIN,used.finish(used.passes.single(),t).bank(t))
        assertNull(s.copy(holds=listOf(Cooldown(pkg,t,t+MIN))).spendVault(pkg,2,t))
    }
}
