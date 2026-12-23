package lab.shell.tv

import lab.shell.document.PackageName
import lab.shell.document.ThemeName
import lab.shell.document.TvInputId
import lab.shell.screen.ClockFormat
import lab.shell.screen.ScreensaverWait
import lab.shell.screen.ShellSettings
import org.junit.Assert.assertEquals
import org.junit.Test

/** The viewer's settings survive the Shell restarting and being updated. A new store over the same preferences is either. */
class ShellSettingsStoreTest {
    private val prefs = InMemoryPreferences()

    @Test
    fun `everything set is there after a restart`() {
        val set = ShellSettings(
            "Cinema", ClockFormat.TwelveHour, showsDate = true, continueWatchingOnHome = false,
            mapOf(TvInputId("hw1") to "PlayStation"), setOf(PackageName("com.netflix.ninja")), ScreensaverWait.Never,
        )

        ShellSettingsStore(prefs).save(set)

        assertEquals(set, ShellSettingsStore(prefs).load())
    }

    @Test
    fun `clearing the TV's name forgets it and keeps the rest`() {
        val store = ShellSettingsStore(prefs)
        store.save(ShellSettings(tvName = "Cinema", showsDate = true))

        store.save(store.load().copy(tvName = null))

        assertEquals(ShellSettings(showsDate = true), ShellSettingsStore(prefs).load())
    }

    @Test
    fun `updated from 0_4_0, which had no such settings, the Shell looks as it did`() {
        assertEquals(ShellSettings(null, ClockFormat.TwentyFourHour, showsDate = false, continueWatchingOnHome = true), ShellSettingsStore(prefs).load())
    }

    @Test
    fun `the Theme chosen in 0_4_0 is still read`() {
        // The key as 0.4.0 wrote it, spelled out: changing it would make a TV forget what it was set to.
        val theme = InMemoryPreferences().apply { edit().putString("chosen", "tokyo-night").apply() }

        assertEquals(ThemeName("tokyo-night"), ThemeChoiceStore(theme).load())
    }

    @Test
    fun `what 0_5_0 stored is still read`() {
        // As above, for the releases after this one: these keys and values never change meaning.
        prefs.edit().putString("tv-name", "Cinema").putString("clock", "12h").putBoolean("date", true)
            .putBoolean("continue-watching-on-home", false).apply()

        assertEquals(ShellSettings("Cinema", ClockFormat.TwelveHour, true, false), ShellSettingsStore(prefs).load())
    }

    @Test
    fun `every wait for the Screensaver is kept, by keys that never change`() {
        val kept = ScreensaverWait.entries.map { wait ->
            ShellSettingsStore(prefs).save(ShellSettings(screensaver = wait))
            assertEquals(wait, ShellSettingsStore(prefs).load().screensaver)
            prefs.getString("screensaver", null)
        }
        assertEquals(listOf("2m", "5m", "10m", "off"), kept)
    }

    @Test
    fun `the Apps hidden in 0_10_0 are still read`() {
        prefs.edit().putStringSet("hidden-apps", setOf("com.netflix.ninja")).apply()

        assertEquals(ShellSettings(hiddenApps = setOf(PackageName("com.netflix.ninja"))), ShellSettingsStore(prefs).load())
    }

    @Test
    fun `Input names stored by 0_10_0 are still read, and ones that can't be leave the other settings`() {
        prefs.edit().putString("input-names", "{\"hw1\":\"PlayStation\"}").putString("tv-name", "Cinema").apply()
        assertEquals(ShellSettings("Cinema", inputNames = mapOf(TvInputId("hw1") to "PlayStation")), ShellSettingsStore(prefs).load())

        prefs.edit().putString("input-names", "[oops").apply()
        assertEquals(ShellSettings("Cinema"), ShellSettingsStore(prefs).load())
    }

    @Test
    fun `a value this Shell doesn't know takes its default and leaves the other settings`() {
        prefs.edit().putString("clock", "swatch-beats").putString("tv-name", "Cinema").apply()

        assertEquals(ShellSettings(tvName = "Cinema"), ShellSettingsStore(prefs).load())
    }
}
