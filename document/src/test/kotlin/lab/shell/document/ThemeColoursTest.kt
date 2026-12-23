package lab.shell.document

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A Theme's Colour Roles, from its `colors.toml`. */
class ThemeColoursTest {
    /** A dark palette with each role's own key. */
    private val ember = mapOf(
        "darker_background" to "#301000", "bright_foreground" to "#F5E6D8", "dark_foreground" to "#C0A090", "accent" to "#F0A040",
        "lighter_background" to "#4A2A18", "green" to "#80C060", "red" to "#E06050", "yellow" to "#E0C050",
    )
    private val problems = mutableListOf<String>()

    private fun roles(colors: Map<String, String>) = resolveColourRoles("ember", colors, problems)

    @Test
    fun `each role comes from its own key, and nothing falls back`() {
        val expected = ColourRoles(
            ink = "#301000", text = "#F5E6D8", textDim = "#C0A090", accent = "#F0A040",
            glass = "#4A2A18", green = "#80C060", red = "#E06050", yellow = "#E0C050",
        )
        assertEquals(expected, roles(ember))
        assertEquals(emptyList(), problems)
    }

    @Test
    fun `a missing key makes only its role fall back to shell's`() {
        assertEquals(roles(ember).copy(accent = ColourRoles.Shell.accent), roles(ember - "accent"))
        assertTrue(problems.single().contains("missing accent"), "$problems")
    }

    @Test
    fun `text, dim text or an accent that isn't readable on ink falls back to shell's`() {
        for ((key, role) in listOf("bright_foreground" to ColourRoles::text, "dark_foreground" to ColourRoles::textDim, "accent" to ColourRoles::accent)) {
            problems.clear()
            assertEquals(role.get(ColourRoles.Shell), role.get(roles(ember + (key to "#402010"))), key)
            assertTrue(problems.first().contains(role.name), "$problems")
        }
    }

    @Test
    fun `dim text under 6 to 1 on ink is taken towards text until it has that, and no further`() {
        val roles = roles(ember + ("dark_foreground" to "#A08070"))

        assertTrue(contrast(roles.textDim, roles.ink) in 6.0..6.3, roles.textDim)
        assertEquals(emptyList(), problems)
    }

    @Test
    fun `dim text where even text is under 6 to 1 on ink is text`() {
        val roles = roles(ember + mapOf("darker_background" to "#404040", "bright_foreground" to "#B4B4B4", "dark_foreground" to "#A0A0A0"))

        assertEquals("#B4B4B4", roles.textDim)
    }

    /** The Themes in the APK, by name. */
    private val bundled = File("../tv/src/main/assets/themes").listFiles()!!.associate { it.name to bundledColours(it.resolve(COLORS_TOML).readText()) }

    @Test
    fun `the Themes that come with the Shell give every role from Omarchy's own keys, with only their dim text changed`() {
        assertEquals(
            mapOf(
                "catppuccin-latte" to ColourRoles(
                    ink = "#EFF1F5", text = "#4C4F69", textDim = "#565972", accent = "#1E66F5",
                    glass = "#BCC0CC", green = "#40A02B", red = "#D20F39", yellow = "#DF8E1D",
                ),
                "tokyo-night" to ColourRoles(
                    ink = "#1A1B26", text = "#A9B1D6", textDim = "#9198B9", accent = "#7AA2F7",
                    glass = "#32344A", green = "#9ECE6A", red = "#F7768E", yellow = "#E0AF68",
                ),
            ),
            bundled.mapValues { (name, colours) -> resolveColourRoles(name, colours, problems) },
        )
        assertEquals(emptyList(), problems)
    }
}
