package lab.shell.screen

import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A Section with nothing focusable in it strands the viewer, so no shown Section may be empty. */
class FocusableSectionsTest {

    /** A home document with nothing in it: no Launch Tiles, and nothing to continue watching. */
    private val emptyDocument = HomeDocument(home = HomeContent(launchTiles = emptyList()))
    private val shown = HomeState(emptyDocument)

    @Test
    fun `every Section of the full home screen has something focusable, even with an empty home document and no Apps`() {
        val sections = screenOn(Section.Home).sections
        assertEquals(Section.entries.toList(), sections)

        for (section in sections) {
            val screen = screenOn(section)

            assertEquals(section, screen.chosenSection)
            assertTrue("$section has nothing to focus", screen.contentPane.isNotEmpty())
        }
    }

    @Test
    fun `every Section there is at start-up, before the first home document, has something focusable, even with no Apps reported`() {
        for (section in screenAtStart().sections) {
            val screen = screenAtStart(emptyList(), focus(section))

            assertEquals(section, screen.chosenSection)
            assertTrue("$section has nothing to focus", screen.contentPane.isNotEmpty())
        }
    }

    @Test
    fun `Watch holds one placeholder saying what will be there`() {
        val placeholder = screenOn(Section.Watch).contentPane.single() as Tile.Placeholder

        assertTrue(placeholder.message, placeholder.message.contains("will show here"))
    }

    @Test
    fun `Home with no Launch Tiles chosen holds a placeholder rather than nothing`() {
        assertTrue(screenOn(Section.Home).contentPane.single() is Tile.Placeholder)
    }

    private fun screenOn(section: Section): Screen =
        screenState(shown, emptyList(), ViewerState().after(focus(section), shown))
}
