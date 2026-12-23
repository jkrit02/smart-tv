package lab.shell.screen

import lab.shell.document.ContinueWatchingItem
import lab.shell.document.Destination
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import lab.shell.document.JellyfinItemId
import lab.shell.document.LaunchTile
import lab.shell.document.PackageName
import lab.shell.document.TvInputId
import lab.shell.document.WatchContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** What the viewer can set in Settings beside the Theme, and what each setting changes. */
class ShellSettingsTest {
    private val jellyfin = LaunchTile("Jellyfin", Destination.App(PackageName("org.jellyfin.androidtv")))
    private val document = HomeDocument(
        home = HomeContent(listOf(jellyfin), continueWatchingShown = 3),
        watch = WatchContent(listOf(ContinueWatchingItem(JellyfinItemId("1"), "Severance", "18 min left", 0.5f))),
    )
    private val home = HomeState(document)

    private fun screen(settings: ShellSettings, section: Section = Section.Home) =
        screenState(home, emptyList(), viewerAfter(focus(section), home = home), settings = settings)

    private fun Screen.setting(title: String) = contentPane.filterIsInstance<Tile.Setting>().single { it.title == title }

    /** The settings after OK on the setting [title]. */
    private fun ShellSettings.pressed(title: String) = (screen(this, Section.Settings).setting(title).opens as Opening.ChangeSettings).settings

    @Test
    fun `the Sidebar shows the name given on the TV, before the first home document too, and TV without one`() {
        val named = ShellSettings(tvName = "Cinema")

        assertEquals("TV", screen(ShellSettings()).tvName)
        assertEquals("Cinema", screen(named).tvName)
        assertEquals("Cinema", screenState(HomeState(), emptyList(), ViewerState(), settings = named).tvName)
    }

    @Test
    fun `OK on TV name asks for one, starting from the name shown, which is TV until it's named`() {
        assertEquals(Opening.NameTv("TV"), screen(ShellSettings(), Section.Settings).setting("TV name").opens)
        assertEquals(Opening.NameTv("Cinema"), screen(ShellSettings(tvName = "Cinema"), Section.Settings).setting("TV name").opens)
    }

    @Test
    fun `a typed name is tidied, and a blank one or TV is none`() {
        assertEquals("Guest Room", tvNameFrom("  Guest \n Room "))
        assertEquals("Zoë's TV 📺", tvNameFrom("Zoë's TV 📺"))
        assertEquals(MAX_TV_NAME, tvNameFrom("x".repeat(100))!!.length)
        assertNull(tvNameFrom("   "))
        assertNull(tvNameFrom("TV"))
    }

    @Test
    fun `an Input takes the name typed for it, tidied, and blank or the TV's own name forgets it`() {
        val hdmi = TvInputId("hw1")
        val other = ShellSettings(tvName = "Cinema", inputNames = mapOf(TvInputId("hw2") to "Switch"))
        val named = other.withInputName(hdmi, "HDMI 1", "  Play \n Station ")

        assertEquals("Play Station", named.inputNames[hdmi])
        assertEquals(MAX_INPUT_NAME, other.withInputName(hdmi, "HDMI 1", "x".repeat(100)).inputNames[hdmi]!!.length)
        assertEquals(other, named.withInputName(hdmi, "HDMI 1", " "))
        assertEquals(other, named.withInputName(hdmi, "HDMI 1", "HDMI 1"))
    }

    @Test
    fun `OK on each other setting switches only that one, and OK again switches it back`() {
        val before = ShellSettings(tvName = "Cinema")
        val switched = mapOf(
            "Clock" to before.copy(clock = ClockFormat.TwelveHour),
            "Date" to before.copy(showsDate = true),
            "Continue Watching" to before.copy(continueWatchingOnHome = false),
        )
        for ((title, after) in switched) {
            assertEquals(title, after, before.pressed(title))
            assertEquals(title, before, after.pressed(title))
        }
    }

    @Test
    fun `OK on Screensaver goes through its waits and off, and round again`() {
        val waits = generateSequence(ShellSettings()) { it.pressed("Screensaver") }.take(5).map { it.screensaver.minutes }.toList()

        assertEquals(listOf(5, 10, null, 2, 5), waits)
    }

    @Test
    fun `focus stays on a setting as it's switched`() {
        val viewer = viewerAfter(focus(Section.Settings), focusTile("setting:Clock"), home = home)

        for (clock in ClockFormat.entries) {
            val screen = screenState(home, emptyList(), viewer, settings = ShellSettings(clock = clock))
            assertEquals(Focus.OnTile(Section.Settings, "setting:Clock"), screen.focus)
        }
    }

    @Test
    fun `the clock tells the time in 24 or 12 hours, noon and midnight as 12`() {
        val utc = TimeZone.getTimeZone("UTC")
        fun at(hour: Int, format: ClockFormat) = clockTime(Date((hour * 60 + 5) * 60_000L), format, Locale.US, utc)

        assertEquals(listOf("00:05", "09:05", "12:05", "21:05"), listOf(0, 9, 12, 21).map { at(it, ClockFormat.TwentyFourHour).digits })
        assertNull(at(21, ClockFormat.TwentyFourHour).half)
        assertEquals(
            listOf(ClockTime("12:05", "AM"), ClockTime("9:05", "AM"), ClockTime("12:05", "PM"), ClockTime("9:05", "PM")),
            listOf(0, 9, 12, 21).map { at(it, ClockFormat.TwelveHour) },
        )
    }

    @Test
    fun `Continue Watching kept off Home is still in Watch`() {
        val watchOnly = ShellSettings(continueWatchingOnHome = false)

        assertEquals(listOf(Tile.Launch(jellyfin)), screen(watchOnly).contentPane)
        assertEquals(listOf("watch:1"), screen(watchOnly, Section.Watch).contentPane.map { it.key })
        assertEquals(2, screen(ShellSettings()).contentPane.size)
    }
}
