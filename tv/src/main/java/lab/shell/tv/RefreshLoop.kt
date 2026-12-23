package lab.shell.tv

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

/**
 * When the Shell makes its home document again while it's in the foreground: at once when it [run]s, again [firstWaitMs]
 * later, then every [intervalMs]; and at once whenever it's asked to [refreshNow], as when a Theme is chosen, so the
 * Shell is redrawn in it straight away.
 */
class RefreshLoop(private val firstWaitMs: Long, private val intervalMs: Long) {
    /** Any number of asks before the next refresh starts are one refresh. */
    private val asked = Channel<Unit>(Channel.CONFLATED)

    /** Ends the current wait, so the next refresh starts now; during a refresh, the next starts as soon as it's done. */
    fun refreshNow() {
        asked.trySend(Unit)
    }

    /** Calls [refresh], then waits, again and again until cancelled. */
    suspend fun run(refresh: suspend () -> Unit): Nothing {
        var wait = firstWaitMs
        while (true) {
            refresh()
            withTimeoutOrNull(wait) { asked.receive() }
            wait = intervalMs
        }
    }
}
