package to.kryo.hold
import org.junit.Assert.*
import org.junit.Test
class VersionTest {
    @Test fun passTime(){
        val t=1700000000000L
        for(single in listOf(true,false)){
            val a=Access("video",setOf("video"),t,t+5*MIN,5,single)
            val b=a.visit(null,t+MIN)
            val state=State(ready=true,disclosure=true,passes=listOf(b)).tick(t+DAY)
            assertEquals(4*MIN,state.passes.single().remaining(t+DAY))
            assertNull(state.block("video",t+DAY))
            val c=b.visit("video",t+DAY)
            assertEquals(3*MIN,c.remaining(t+DAY+MIN))
            assertEquals(3*MIN,c.visit("other",t+DAY+MIN).remaining(t+2*DAY))
            assertEquals(0L,c.remaining(t+DAY+4*MIN))
        }
    }
    @Test fun strict(){
        for((reason,expected) in mapOf("I'm bored" to "HHHHH","just checking" to "HHHHH","nothing specific" to "HHHHH","reply" to "PPPHH","reply today please" to "PPPHH","reply about tickets" to "PPPPH","reply to Sarah" to "PPPPH","call mom about tickets" to "PPPPP")){
            val actual=(1..5).joinToString(""){if(Rules.judge(ReasonContext(Profile(strict=it),reason)).pass)"P" else "H"}
            println("$reason $actual")
            assertEquals(reason,expected,actual)
        }
    }
    @Test fun spam(){
        val s=State().log(Entry(100,"video","Call Mom","Attempt"))
        assertTrue(s.spam("video","",120))
        assertTrue(s.spam("video","different",120))
        assertTrue(s.spam("video","call mom!",60000))
        assertFalse(s.spam("video","different",60000))
    }
    @Test fun releaseOrder(){
        assertFalse(newer("v"+BuildConfig.VERSION_NAME))
        assertFalse(newer(BuildConfig.VERSION_NAME+".0"))
        assertFalse(newer("v0.5"))
        assertFalse(newer("v3.0-beta"))
        assertFalse(newer("v0.10"))
        assertFalse(newer("1.0"))
        assertTrue(newer("1.0.1"))
        assertTrue(newer("v1.10"))
    }
}
