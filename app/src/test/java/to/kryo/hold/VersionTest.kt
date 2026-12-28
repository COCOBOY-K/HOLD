package to.kryo.hold
import org.junit.Assert.*
import org.junit.Test
class VersionTest {
    @Test fun releaseOrder(){
        assertFalse(newer("v"+BuildConfig.VERSION_NAME))
        assertFalse(newer(BuildConfig.VERSION_NAME+".0"))
        assertFalse(newer("v0.5"))
        assertFalse(newer("v3.0-beta"))
        assertTrue(newer("v0.10"))
        assertTrue(newer("1.0"))
    }
}
