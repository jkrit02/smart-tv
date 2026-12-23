package lab.shell.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What the Backdrop fades between when focus moves, possibly mid-fade. It draws only two images (ADR-0004),
 * so a fade that's interrupted must choose which two to keep.
 */
class BackdropFadeTest {

    @Test
    fun `at rest, a new item's Backdrop fades in over the one shown`() {
        assertEquals(FadeStart(under = "A", over = "B", from = 0f), fadeStart(under = "Z", over = "A", progress = 1f, next = "B"))
    }

    @Test
    fun `refocusing before a fade is half done keeps the older Backdrop underneath, since it still dominates`() {
        assertEquals(FadeStart(under = "A", over = "C", from = 0f), fadeStart(under = "A", over = "B", progress = 0.3f, next = "C"))
    }

    @Test
    fun `refocusing after a fade is half done keeps the newer Backdrop underneath, since it now dominates`() {
        assertEquals(FadeStart(under = "B", over = "C", from = 0f), fadeStart(under = "A", over = "B", progress = 0.7f, next = "C"))
    }

    @Test
    fun `refocusing back to the Backdrop being faded out reverses the fade from where it is, so nothing pops`() {
        assertEquals(FadeStart(under = "B", over = "A", from = 0.7f), fadeStart(under = "A", over = "B", progress = 0.3f, next = "A"))
    }

    @Test
    fun `refocusing an item with the Backdrop being faded in carries on with the same fade`() {
        assertEquals(FadeStart(under = "A", over = "B", from = 0.3f), fadeStart(under = "A", over = "B", progress = 0.3f, next = "B"))
    }
}
