package lab.shell.tv

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertNull
import org.junit.Test

/** When the Shell makes its home document again while it's in the foreground. Its waits here are a minute, far longer than any test. */
class RefreshLoopTest {

    private val loop = RefreshLoop(firstWaitMs = 60_000, intervalMs = 60_000)
    private val refreshes = Channel<Unit>(Channel.UNLIMITED)

    /** Waits for the next refresh, failing if it takes anything like a wait. */
    private suspend fun nextRefresh() = withTimeout(5_000) { refreshes.receive() }

    @Test
    fun `it refreshes at once, then not again until its wait is over`() = runBlocking {
        val running = launch { loop.run { refreshes.send(Unit) } }

        nextRefresh()
        assertNull(withTimeoutOrNull(300) { refreshes.receive() })
        running.cancel()
    }

    @Test
    fun `asked to refresh now, as when a Theme is chosen, it refreshes straight away rather than at the end of its wait`() = runBlocking {
        val running = launch { loop.run { refreshes.send(Unit) } }
        nextRefresh()

        loop.refreshNow()

        nextRefresh()
        running.cancel()
    }

    @Test
    fun `being asked to refresh now several times during a refresh makes one more refresh, not one each`() = runBlocking {
        val first = CompletableDeferred<Unit>()
        val running = launch {
            loop.run {
                refreshes.send(Unit)
                first.await()
            }
        }
        nextRefresh()

        repeat(3) { loop.refreshNow() }
        first.complete(Unit)

        nextRefresh()
        assertNull(withTimeoutOrNull(300) { refreshes.receive() })
        running.cancel()
    }
}
