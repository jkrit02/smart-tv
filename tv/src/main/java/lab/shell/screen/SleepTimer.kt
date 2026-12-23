package lab.shell.screen

/** The Sleep Timer as the Shell shows it: turning the TV off after a while, whatever is on screen by then. */
data class SleepTimer(
    /** Whether the viewer has let the Shell turn the TV off, in the TV's own settings (ADR-0011). */
    val allowed: Boolean = false,
    /** In how many minutes the TV turns off, begun ones included, or null while the timer isn't set. */
    val minutesLeft: Int? = null,
    /** Whether this TV has a way for it to work, which came with Android 9: without, Settings leaves it out. */
    val isPossible: Boolean = true,
)

/** How long the Sleep Timer can be set for, in minutes. */
val SLEEP_TIMES = listOf(15, 30, 45, 60, 90, 120)

/** [millis] in minutes, counting one that has begun as whole, so a timer just set shows what it was set to. */
fun minutesLeft(millis: Long): Int = ((millis + 59_999) / 60_000).toInt()

/** What the Sleep Timer's page shows. */
internal fun SleepTimer.tiles(): List<Tile> {
    if (!allowed) {
        return listOf(
            Tile.Setting("Allow it on this TV", "Open", "In the TV's settings, find Accessibility and turn on Shell sleep timer", Opening.AllowSleepTimer, "sleep:allow"),
        )
    }
    val stop = minutesLeft?.let { Tile.Setting("Keep the TV on", "$it min left", "Stops the timer", Opening.SetSleepTimer(null), "sleep:stop") }
    return listOfNotNull(stop) + SLEEP_TIMES.map { Tile.Setting("In $it minutes", "", "", Opening.SetSleepTimer(it), "sleep:$it") }
}
