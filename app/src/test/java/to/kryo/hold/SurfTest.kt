package to.kryo.hold

import org.junit.Assert.*
import org.junit.Test

class SurfTest {
    @Test fun clearEndpoints(){
        for(dir in intArrayOf(-1,1))for(i in 0..36){
            val a=computeWaveFrontX(800f,i/36f,0f,.3f,dir)
            val b=computeWaveFrontX(800f,i/36f,1f,.9f,dir)
            assertEquals(if(dir<0)944f else -144f,a,.01f)
            assertEquals(if(dir<0)-144f else 944f,b,.01f)
        }
    }
    @Test fun crestFollowsDirection(){
        val left=computeWaveFrontX(1000f,.5f,.5f,.2f,-1)
        val right=computeWaveFrontX(1000f,.5f,.5f,.2f,1)
        assertEquals(120f,right-left,.01f)
    }
    @Test fun boundaries(){
        assertFalse(commits(73.9f,459f))
        assertTrue(commits(74f,0f))
        assertTrue(commits(12f,460f))
        assertFalse(commits(12f,-600f))
    }
    @Test fun ditherIsRepeatable(){
        for(i in -16..24)for(j in 0..38){
            val first=dither(i,j,7)
            assertTrue(first in 0f..1f)
            assertEquals(first,dither(i,j,7),0f)
        }
    }
    @Test fun navigationDirections(){
        assertEquals(-1,navDirection("Today","Insights"))
        assertEquals(1,navDirection("Limits","Today"))
        assertEquals(-1,navDirection("Setup4","Setup5"))
        assertEquals(1,navDirection("Permissions","Settings"))
        assertEquals(-1,navDirection("Ready","Today"))
    }
}
