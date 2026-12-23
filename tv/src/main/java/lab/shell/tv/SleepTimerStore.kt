package lab.shell.tv

import android.content.Context
import android.content.SharedPreferences

/**
 * Keeps when the TV is to turn off, so the Sleep Timer goes on if Android restarts the Shell, as an Update does. The time is on
 * the clock that counts from when the TV started, so it's only good for that [boot]: restarting the TV stops the timer.
 */
class SleepTimerStore(private val prefs: SharedPreferences, private val boot: Int) {
    constructor(context: Context, boot: Int) : this(context.getSharedPreferences("sleep-timer", Context.MODE_PRIVATE), boot)

    /** When the TV is to turn off, or null if the timer isn't set or it should already have been at [now]. */
    fun load(now: Long): Long? =
        if (prefs.getInt(BOOT, NO_BOOT) == boot) prefs.getLong(OFF_AT, 0).takeIf { it > now } else null

    fun save(offAt: Long?) {
        val edit = prefs.edit()
        if (offAt == null) edit.remove(OFF_AT).remove(BOOT) else edit.putLong(OFF_AT, offAt).putInt(BOOT, boot)
        edit.apply()
    }

    private companion object {
        const val OFF_AT = "off-at"
        const val BOOT = "boot"
        const val NO_BOOT = -1
    }
}
