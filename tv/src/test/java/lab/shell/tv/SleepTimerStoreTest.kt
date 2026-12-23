package lab.shell.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The Sleep Timer goes on when the Shell restarts, and only then. */
class SleepTimerStoreTest {
    private val prefs = InMemoryPreferences()

    @Test
    fun `a timer goes on after the Shell restarts`() {
        SleepTimerStore(prefs, boot = 3).save(5_000)

        assertEquals(5_000L, SleepTimerStore(prefs, boot = 3).load(now = 4_000))
    }

    @Test
    fun `a timer that should have run out while the Shell was gone doesn't turn the TV off late`() {
        SleepTimerStore(prefs, boot = 3).save(5_000)

        assertNull(SleepTimerStore(prefs, boot = 3).load(now = 5_000))
    }

    @Test
    fun `restarting the TV stops the timer, as its clock starts again`() {
        SleepTimerStore(prefs, boot = 3).save(5_000)

        assertNull(SleepTimerStore(prefs, boot = 4).load(now = 100))
    }

    @Test
    fun `a stopped timer stays stopped, and there's none to begin with`() {
        val store = SleepTimerStore(prefs, boot = 3)
        assertNull(store.load(now = 0))

        store.save(5_000)
        store.save(null)

        assertNull(store.load(now = 0))
    }
}
