package lab.shell.tv

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * Whether nobody has used the remote on the Shell for a while, by [now] in ms: [idle] is then true, read as Compose state,
 * until it's [used]. It's used from the main thread.
 */
class IdleWatch(private val now: () -> Long = SystemClock::uptimeMillis) {
    private var lastUsed = now()

    var idle by mutableStateOf(false)
        private set

    fun used() {
        lastUsed = now()
        idle = false
    }

    /** Sees whether it has been left alone for [waitMs]; null is never, and starts the wait over. */
    fun look(waitMs: Long?) {
        if (waitMs == null) used() else if (now() - lastUsed >= waitMs) idle = true
    }

    /** Looks every second until cancelled, as when another App opens, starting as just used. */
    suspend fun run(waitMs: () -> Long?): Nothing {
        try {
            used()
            while (true) {
                look(waitMs())
                delay(1_000)
            }
        } finally {
            used()
        }
    }
}

/**
 * How long to wait for the Screensaver when the viewer chose [chosenMs] and the TV starts its own after [tvMs]: a little less
 * than the TV's, which would otherwise always come first.
 */
fun screensaverWait(chosenMs: Long, tvMs: Long?): Long =
    if (tvMs == null || tvMs < LEAST_MS) chosenMs else minOf(chosenMs, tvMs - BEFORE_TV_MS)

private const val LEAST_MS = 60_000L
private const val BEFORE_TV_MS = 15_000L
