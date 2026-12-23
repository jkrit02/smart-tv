package lab.shell.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Turning the TV off after a while, from Settings. */
class SleepTimerTest {
    private fun screen(timer: SleepTimer, vararg actions: ViewerAction): Screen =
        screenState(HomeState(), emptyList(), viewerAfter(*actions), sleepTimer = timer)

    private fun page(timer: SleepTimer, vararg then: ViewerAction) =
        screen(timer, focus(Section.Settings), ViewerAction.OpenPage(SettingsPage.SleepTimer), *then)

    private val Screen.settings get() = contentPane.map { it as Tile.Setting }

    @Test
    fun `Settings says whether the timer is set, and opens its page`() {
        fun link(timer: SleepTimer) = screen(timer, focus(Section.Settings)).settings.single { it.title == "Sleep timer" }

        assertEquals("Off", link(SleepTimer(allowed = true)).value)
        assertEquals("42 min left", link(SleepTimer(allowed = true, minutesLeft = 42)).value)
        assertEquals(Opening.Page(SettingsPage.SleepTimer), link(SleepTimer()).opens)
    }

    @Test
    fun `Settings leaves it out on a TV that no App can turn off`() {
        assertEquals(emptyList<Tile>(), screen(SleepTimer(isPossible = false), focus(Section.Settings)).settings.filter { it.title == "Sleep timer" })
    }

    @Test
    fun `until the viewer allows it, all there is to do is allow it`() {
        assertEquals(listOf(Opening.AllowSleepTimer), page(SleepTimer()).contentPane.map { it.opens })
    }

    @Test
    fun `once it's allowed it can be set, with focus staying on the page`() {
        val screen = page(SleepTimer(allowed = true), focusTile("sleep:allow"))

        assertEquals(SLEEP_TIMES.map { Opening.SetSleepTimer(it) }, screen.contentPane.map { it.opens })
        assertEquals(Focus.OnTile(Section.Settings, "sleep:15"), screen.focus)
    }

    @Test
    fun `while it's set it can be stopped, or set to another time`() {
        val screen = page(SleepTimer(allowed = true, minutesLeft = 7))

        assertEquals(listOf(null) + SLEEP_TIMES, screen.contentPane.map { (it.opens as Opening.SetSleepTimer).minutes })
        assertEquals("7 min left", screen.settings.first().value)
    }

    @Test
    fun `the Sidebar says when the TV turns off, in every Section`() {
        assertEquals(30, screen(SleepTimer(allowed = true, minutesLeft = 30)).turnsOffIn)
        assertNull(screen(SleepTimer(allowed = true)).turnsOffIn)
    }

    @Test
    fun `a minute that has begun counts as whole`() {
        assertEquals(listOf(30, 30, 29, 1, 1), listOf(1_800_000L, 1_740_001, 1_740_000, 60_000, 1).map(::minutesLeft))
    }
}
