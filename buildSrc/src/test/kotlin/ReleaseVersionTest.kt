import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseVersionTest {
    @Test fun `a tag's version is the versionName, without the v`() {
        assertEquals("1.4.2", ReleaseVersion.of("v1.4.2").name)
    }

    @Test fun `the versionCode spells out major, minor and patch`() {
        assertEquals(1_004_002, ReleaseVersion.of("v1.4.2").code)
    }

    @Test fun `a later release always has a greater versionCode`() {
        val inOrder = listOf("v0.1.0", "v0.1.9", "v0.1.10", "v0.2.0", "v0.10.0", "v1.0.0", "v1.0.999", "v2.0.0")
        val codes = inOrder.map { ReleaseVersion.of(it).code }
        assertTrue(codes.toString(), codes.zipWithNext().all { (a, b) -> a < b })
    }

    @Test fun `a version given without the v, as from the Actions tab, is the same release`() {
        assertEquals(ReleaseVersion.of("v1.4.2"), ReleaseVersion.of("1.4.2"))
    }

    @Test fun `a tag that isn't major, minor and patch is refused, naming the tag`() {
        for (tag in listOf("v1.4", "v1.4.2-rc1", "vnext", "v1.1000.0", "v1.0.1000", "v2100.0.0", "")) {
            val refused = assertThrows(IllegalArgumentException::class.java) { ReleaseVersion.of(tag) }
            assertTrue(refused.message, refused.message!!.contains("\"$tag\""))
        }
    }
}
