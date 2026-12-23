package lab.shell.tv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePressesTest {
    private val presses = HomePresses()

    @Test
    fun `the Shell opens over the TV's own home screen`() {
        assertTrue(presses.tvHomeShown(0))
    }

    @Test
    fun `the TV's own home screen stays once the viewer asks for it, until they press Home`() {
        presses.wantsTvHome()
        assertFalse(presses.tvHomeShown(0))
        assertFalse(presses.tvHomeShown(60_000))

        presses.pressed()
        assertTrue(presses.tvHomeShown(61_000))
    }

    @Test
    fun `a TV that keeps bringing up its own home screen wins, until the viewer presses Home`() {
        assertTrue((1..3).all { presses.tvHomeShown(it * 1_000L) })
        assertFalse(presses.tvHomeShown(4_000))
        assertFalse(presses.tvHomeShown(90_000))

        presses.pressed()
        assertTrue(presses.tvHomeShown(91_000))
    }

    @Test
    fun `coming up now and then isn't fighting`() {
        assertTrue((1..10).all { presses.tvHomeShown(it * 15_000L) })
    }
}
