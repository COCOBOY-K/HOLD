package to.kryo.hold

import org.junit.Assert.*
import org.junit.Test

class PolicyTest {
    @Test fun countdownAndQuarters(){
        assertEquals(Threshold(0,46),threshold(14999,1))
        assertEquals(Threshold(1,45),threshold(15000,1))
        assertEquals(Threshold(2,30),threshold(30000,1))
        assertEquals(Threshold(3,15),threshold(45000,1))
        assertEquals(Threshold(3,1),threshold(59999,1))
        assertEquals(Threshold(4,0),threshold(60002,1))
    }
    @Test fun oncePerDayAndApplication(){
        val t=1800000000000L
        val s=State().seen("x",t,2)
        assertFalse(s.crossing("x",t,1))
        assertFalse(s.crossing("x",t,2))
        assertTrue(s.crossing("x",t,3))
        assertTrue(s.crossing("y",t,2))
        assertTrue(s.crossing("x",t+86400000L,1))
        assertFalse(s.copy(quarters=false).crossing("y",t,1))
        assertFalse(s.copy(mutedApps=setOf("x")).crossing("x",t,3))
    }
    @Test fun specificReasons(){
        assertEquals(Need.Shared,Proof.kind("My friend sent me something"))
        assertEquals(Need.Shared,Proof.kind("Someone shared a reel"))
        assertEquals(Need.None,Proof.kind("Reply to my friend and leave"))
        assertEquals(Need.None,Proof.kind("Just bored"))
        assertEquals(Need.Address,Proof.kind("I need the address"))
        assertTrue(Proof.address("We meet at 22 Pine Street"))
        assertFalse(Proof.address("at the park"))
        assertFalse(Proof.denied().pass)
    }
    @Test fun appSpecificProof(){
        val ig="com.instagram.android"
        assertEquals(3,Proof.minutes(ig,"https://www.instagram.com/reel/abcd_123/"))
        assertEquals(10,Proof.minutes("com.google.android.youtube","https://youtu.be/abcd1234XYZ"))
        for(url in listOf("https://instagram.com.evil.example/reel/abcd_123","https://instagram.com/home","https://foo@instagram.com/p/abcd_123","http://instagram.com/p/abcd_123","https://youtu.be/abcd1234XYZ",""))assertNull(Proof.minutes(ig,url))
        val url="https://example.org/item/43"
        assertNull(Proof.minutes("other",url))
        assertEquals(4,Proof.minutes("other",url,setOf("example.org")))
    }
}
