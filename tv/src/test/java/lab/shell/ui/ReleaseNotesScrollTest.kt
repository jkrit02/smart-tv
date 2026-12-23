package lab.shell.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Up and Down in What's new, in a list 100 high. */
class ReleaseNotesScrollTest {

    @Test
    fun `Down goes through a tall version in steps, stops at its end, then leaves it`() {
        assertEquals(60, scrollWithin(offset = 0, size = 190, viewport = 100, down = true))
        assertEquals(30, scrollWithin(offset = -60, size = 190, viewport = 100, down = true))
        assertEquals(0, scrollWithin(offset = -90, size = 190, viewport = 100, down = true))
    }

    @Test
    fun `Up goes back through it the same way`() {
        assertEquals(-60, scrollWithin(offset = -90, size = 190, viewport = 100, down = false))
        assertEquals(-30, scrollWithin(offset = -30, size = 190, viewport = 100, down = false))
        assertEquals(0, scrollWithin(offset = 0, size = 190, viewport = 100, down = false))
    }

    @Test
    fun `a version that is all in view doesn't scroll`() {
        assertEquals(0, scrollWithin(offset = 20, size = 50, viewport = 100, down = true))
        assertEquals(0, scrollWithin(offset = 20, size = 50, viewport = 100, down = false))
    }
}
