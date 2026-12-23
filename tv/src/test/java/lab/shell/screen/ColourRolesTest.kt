package lab.shell.screen

import lab.shell.document.ColourRoles
import lab.shell.document.HomeContent
import lab.shell.document.HomeDocument
import org.junit.Assert.assertEquals
import org.junit.Test

/** The Colour Roles the Shell draws with: the chosen Theme's, from the home document, or the built-in `shell` roles. */
class ColourRolesTest {

    // A Tokyo Night palette, after Omarchy's (MIT).
    private val tokyoNight = ColourRoles(
        ink = "#16161E", text = "#C0CAF5", textDim = "#A9B1D6", accent = "#7AA2F7", glass = "#292E42",
        green = "#9ECE6A", red = "#F7768E", yellow = "#E0AF68",
    )

    @Test
    fun `the Shell draws with the Colour Roles of the home document's Theme`() {
        val home = HomeState(HomeDocument(home = HomeContent(emptyList()), colourRoles = tokyoNight))

        assertEquals(tokyoNight, screenState(home, emptyList(), ViewerState()).colourRoles)
    }

    @Test
    fun `before the first document the Shell draws with the built-in shell roles`() {
        assertEquals(ColourRoles.Shell, screenAtStart().colourRoles)
    }
}
