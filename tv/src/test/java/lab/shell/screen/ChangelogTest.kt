package lab.shell.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** What each release changed, as the changelog tells it and Settings shows it. */
class ChangelogTest {

    @Test
    fun `each version has the changes listed under it, in the file's order, and other text is left out`() {
        val text = "# What's new\n\n- not in a version\n\n## 1.1.0\n\n- One\n- Two\r\n\n## 1.0.0\nWords\n- Three\n"

        assertEquals(listOf(ReleaseNotes("1.1.0", listOf("One", "Two")), ReleaseNotes("1.0.0", listOf("Three"))), releaseNotes(text))
    }

    @Test
    fun `the Shell's own changelog has plain versions, newest first, each with a change`() {
        val releases = releaseNotes(File("src/main/assets/CHANGELOG.md").readText())
        val codes = releases.map { release -> release.version.split(".").map(String::toInt).let { (a, b, c) -> a * 1_000_000 + b * 1_000 + c } }

        assertEquals(codes.sortedDescending().distinct(), codes)
        assertTrue(releases.isNotEmpty() && releases.all { it.changes.isNotEmpty() })
    }

    @Test
    fun `OK on What's new shows the release notes`() {
        val tile = screenAtStart(emptyList(), focus(Section.Settings)).contentPane.filterIsInstance<Tile.Setting>().single { it.title == "What's new" }

        assertEquals(Opening.ShowReleaseNotes, tile.opens)
    }
}
