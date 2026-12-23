package lab.shell.tv

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import lab.shell.document.PackageName
import lab.shell.document.TvInputId
import lab.shell.screen.ClockFormat
import lab.shell.screen.ScreensaverWait
import lab.shell.screen.ShellSettings

/**
 * Keeps what the viewer set in Settings on the TV, so it survives the Shell restarting and being updated (ADR-0008).
 *
 * A release reads what every earlier one wrote, so a key and its values never change meaning. A setting that isn't stored,
 * or whose value isn't known, takes its default and leaves the others as they are.
 */
class ShellSettingsStore(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("settings", Context.MODE_PRIVATE))

    fun load(): ShellSettings {
        val defaults = ShellSettings()
        return ShellSettings(
            tvName = prefs.getString(TV_NAME, null),
            clock = when (prefs.getString(CLOCK, null)) {
                CLOCK_12 -> ClockFormat.TwelveHour
                CLOCK_24 -> ClockFormat.TwentyFourHour
                else -> defaults.clock
            },
            showsDate = prefs.getBoolean(SHOWS_DATE, defaults.showsDate),
            continueWatchingOnHome = prefs.getBoolean(CONTINUE_WATCHING_ON_HOME, defaults.continueWatchingOnHome),
            screensaver = prefs.getString(SCREENSAVER, null).let { kept -> ScreensaverWait.entries.find { it.kept == kept } } ?: defaults.screensaver,
            inputNames = prefs.getString(INPUT_NAMES, null)?.let(::inputNames) ?: defaults.inputNames,
            hiddenApps = prefs.getStringSet(HIDDEN_APPS, null).orEmpty().mapTo(LinkedHashSet(), ::PackageName),
        )
    }

    fun save(settings: ShellSettings) {
        prefs.edit()
            // Null removes it.
            .putString(TV_NAME, settings.tvName)
            .putString(CLOCK, when (settings.clock) { ClockFormat.TwelveHour -> CLOCK_12; ClockFormat.TwentyFourHour -> CLOCK_24 })
            .putBoolean(SHOWS_DATE, settings.showsDate)
            .putBoolean(CONTINUE_WATCHING_ON_HOME, settings.continueWatchingOnHome)
            .putString(SCREENSAVER, settings.screensaver.kept)
            .putString(INPUT_NAMES, Json.encodeToString(names, settings.inputNames.mapKeys { it.key.value }))
            .putStringSet(HIDDEN_APPS, settings.hiddenApps.mapTo(HashSet()) { it.value })
            .apply()
    }

    /** As it's stored, e.g. "5m". */
    private val ScreensaverWait.kept: String get() = minutes?.let { "${it}m" } ?: "off"

    private fun inputNames(json: String): Map<TvInputId, String>? =
        // kotlinx.serialization's SerializationException is an IllegalArgumentException.
        try { Json.decodeFromString(names, json).mapKeys { TvInputId(it.key) } } catch (e: IllegalArgumentException) { null }

    private companion object {
        const val TV_NAME = "tv-name"
        const val CLOCK = "clock"
        const val CLOCK_12 = "12h"
        const val CLOCK_24 = "24h"
        const val SHOWS_DATE = "date"
        const val CONTINUE_WATCHING_ON_HOME = "continue-watching-on-home"
        const val SCREENSAVER = "screensaver"
        const val HIDDEN_APPS = "hidden-apps"

        /** A JSON object of names by the Input's id. */
        const val INPUT_NAMES = "input-names"
        val names = MapSerializer(String.serializer(), String.serializer())
    }
}
