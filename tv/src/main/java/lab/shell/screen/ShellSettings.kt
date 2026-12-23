package lab.shell.screen

import lab.shell.document.PackageName
import lab.shell.document.TvInputId
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** How the Sidebar's clock tells the time. */
enum class ClockFormat { TwentyFourHour, TwelveHour }

/** How long the TV is left alone before the Screensaver: [minutes], or null for never. In the order Settings goes through them. */
enum class ScreensaverWait(val minutes: Int?) { TwoMinutes(2), FiveMinutes(5), TenMinutes(10), Never(null);

    val next: ScreensaverWait get() = entries[(ordinal + 1) % entries.size]
}

/**
 * What the viewer has set in Settings, beside the Theme (which has a store of its own, ADR-0005). It's kept on the TV
 * (ADR-0008). Its defaults are how the Shell was before it could be set, so an update changes nothing, but
 * for the Screensaver, which is on.
 */
data class ShellSettings(
    /** The name the viewer gave the TV, or null for none. Made by [tvNameFrom]. */
    val tvName: String? = null,
    val clock: ClockFormat = ClockFormat.TwentyFourHour,
    /** Whether the Sidebar shows the date under the time. */
    val showsDate: Boolean = false,
    /** Whether Home has the Continue Watching shelf; the Watch Section always does. */
    val continueWatchingOnHome: Boolean = true,
    /** The names the viewer gave Inputs, such as "PlayStation" for "HDMI 1". Made by [withInputName]. */
    val inputNames: Map<TvInputId, String> = emptyMap(),
    /** The Apps the viewer hid from the Apps Section. One installed later isn't among them, so it's shown. */
    val hiddenApps: Set<PackageName> = emptySet(),
    val screensaver: ScreensaverWait = ScreensaverWait.FiveMinutes,
) {
    /** These with the Input [id] called what the viewer [typed], or [own], the TV's name for it, if that's blank or the same. */
    fun withInputName(id: TvInputId, own: String, typed: String): ShellSettings {
        val name = tidied(typed, MAX_INPUT_NAME)
        return copy(inputNames = if (name.isEmpty() || name == own) inputNames - id else inputNames + (id to name))
    }
}

/** The longest name an Input can be given, about what its button on Home has room for. */
const val MAX_INPUT_NAME = 20

/** The longest name a TV can be given, about what the Sidebar has room for. */
const val MAX_TV_NAME = 20

/** What a TV nobody has named is called. */
const val UNNAMED_TV = "TV"

/** The name the viewer typed for the TV, tidied, or null if it's blank or [UNNAMED_TV]. */
fun tvNameFrom(typed: String): String? =
    tidied(typed, MAX_TV_NAME).takeUnless { it.isEmpty() || it == UNNAMED_TV }

private fun tidied(typed: String, maxLength: Int) = typed.trim().replace(Regex("\\s+"), " ").take(maxLength).trim()

/** The time as the Sidebar draws it: its digits, and for a 12-hour clock which half of the day, e.g. "PM", drawn small. */
data class ClockTime(val digits: String, val half: String?)

fun clockTime(now: Date, format: ClockFormat, locale: Locale, zone: TimeZone = TimeZone.getDefault()): ClockTime {
    fun text(pattern: String) = SimpleDateFormat(pattern, locale).apply { timeZone = zone }.format(now)
    return when (format) {
        ClockFormat.TwentyFourHour -> ClockTime(text("HH:mm"), null)
        ClockFormat.TwelveHour -> ClockTime(text("h:mm"), text("a").uppercase(locale))
    }
}
