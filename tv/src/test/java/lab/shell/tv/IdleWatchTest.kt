package lab.shell.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the Screensaver comes and goes. */
class IdleWatchTest {
    private var now = 0L
    private val watch = IdleWatch { now }

    private fun idleAt(ms: Long, waitMs: Long? = 1_000): Boolean {
        now = ms
        watch.look(waitMs)
        return watch.idle
    }

    @Test
    fun `it's idle once left alone for the wait, until it's used, and then the wait starts over`() {
        assertFalse(idleAt(999))
        assertTrue(idleAt(1_000))
        assertTrue(idleAt(9_000))

        watch.used()

        assertFalse(watch.idle)
        assertFalse(idleAt(9_999))
        assertTrue(idleAt(10_000))
    }

    @Test
    fun `it's never idle while there's no wait, and the wait starts once there is one`() {
        assertFalse(idleAt(50_000, waitMs = null))
        assertFalse(idleAt(50_999))
        assertTrue(idleAt(51_000))
        assertFalse(idleAt(51_001, waitMs = null))
    }

    @Test
    fun `it comes before the TV's own screensaver`() {
        val chosen = 300_000L
        assertEquals(chosen, screensaverWait(chosen, tvMs = null))
        assertEquals(chosen, screensaverWait(chosen, tvMs = 600_000))
        assertEquals(285_000, screensaverWait(chosen, tvMs = 300_000))
        assertEquals("a TV that says seconds is testing, or wrong", chosen, screensaverWait(chosen, tvMs = 15_000))
    }
}
