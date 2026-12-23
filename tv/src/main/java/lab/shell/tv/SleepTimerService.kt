package lab.shell.tv

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import lab.shell.screen.SleepTimer
import lab.shell.screen.minutesLeft

/**
 * Turns the TV off when the Sleep Timer runs out. Only an accessibility service can do that without a computer or being part of
 * the TV's firmware, and the viewer turns it on in the TV's settings (ADR-0011). The TV keeps it running while it's on, whatever
 * App or Input is on screen, so the timer simply runs here. It's told of nothing that happens on screen.
 *
 * For its last minute a [SleepNotice] over whatever is on lets the viewer keep the TV on. Turning the TV off by hand
 * stops the timer, so it can't turn off a TV that has since been turned on again.
 */
class SleepTimerService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val store by lazy { SleepTimerStore(this, Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, 0)) }
    private val notice by lazy { SleepNotice(this, onKeepOn = { set(null) }) }
    private val tick = Runnable(::update)
    private var offAt: Long? = null
    private var listening = false

    private val turnedOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = set(null)
    }

    override fun onServiceConnected() {
        running = this
        if (!listening) registerReceiver(turnedOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        listening = true
        offAt = store.load(SystemClock.elapsedRealtime())
        update()
    }

    /** Turns the TV off in [minutes], in place of any time set before, or for null leaves it on. */
    private fun set(minutes: Int?) {
        offAt = minutes?.let { SystemClock.elapsedRealtime() + it * 60_000L }
        store.save(offAt)
        notice.hide()
        update()
    }

    /** Shows how long is left, or turns the TV off if none is, and comes back when that next changes. */
    private fun update() {
        handler.removeCallbacks(tick)
        val left = offAt?.let { it - SystemClock.elapsedRealtime() }
        if (left != null && left <= 0) {
            set(null)
            // Always so: before Android 9 the service is off (see the manifest).
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)) Log.w(TAG, "The TV wouldn't turn off")
            return
        }
        _timer.value = SleepTimer(allowed = true, minutesLeft = left?.let(::minutesLeft))
        if (left == null) return
        val step = if (left <= NOTICE_MS) 1_000L else 60_000L
        if (left <= NOTICE_MS) notice.show(((left + 999) / 1_000).toInt())
        // To just past the next whole step, so what's shown is never a step behind.
        handler.postDelayed(tick, (left - 1) % step + 1)
    }

    /** The viewer turned the service off in the TV's settings. */
    override fun onUnbind(intent: Intent?): Boolean {
        stop()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stop()
        super.onDestroy()
    }

    private fun stop() {
        handler.removeCallbacks(tick)
        notice.hide()
        if (listening) unregisterReceiver(turnedOff)
        listening = false
        if (running === this) {
            running = null
            _timer.value = SleepTimer()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    companion object {
        private const val TAG = "Shell"
        private const val NOTICE_MS = 60_000L

        private var running: SleepTimerService? = null
        private val _timer = mutableStateOf(SleepTimer())

        /** The Sleep Timer as it is now. */
        val timer: State<SleepTimer> get() = _timer

        /** Sets the timer to [minutes], or stops it for null; nothing if the viewer hasn't allowed it. Call it from the main thread. */
        fun set(minutes: Int?) {
            running?.set(minutes)
        }

        /** Opens where the viewer allows it. */
        fun openPermission(context: Context) = openAccessibilitySettings(context)
    }
}
