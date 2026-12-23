package lab.shell.tv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StartGuardTest {
    @get:Rule val folder = TemporaryFolder()
    private val file by lazy { File(folder.root, "starts") }

    /** The Shell starting and crashing, [times] times. */
    private fun crash(times: Int, installedAt: Long = 5) = repeat(times) { StartGuard(file, installedAt).starting() }

    @Test
    fun `three starts in a row that don't settle are a Shell that's failing`() {
        crash(2)
        assertFalse(StartGuard(file, 5).isFailing)
        crash(1)
        assertTrue(StartGuard(file, 5).isFailing)
    }

    @Test
    fun `a start that settles forgets those before`() {
        crash(2)
        StartGuard(file, 5).run { starting(); settled() }
        crash(2)
        assertFalse(StartGuard(file, 5).isFailing)
    }

    @Test
    fun `an update starts afresh`() {
        crash(3)
        assertFalse(StartGuard(file, 6).isFailing)
        crash(1, installedAt = 6)
        assertFalse(StartGuard(file, 6).isFailing)
    }

    @Test
    fun `a file cut short is a Shell that hasn't started yet`() {
        file.writeText("5")
        assertFalse(StartGuard(file, 5).isFailing)
        crash(3)
        assertTrue(StartGuard(file, 5).isFailing)
    }
}
