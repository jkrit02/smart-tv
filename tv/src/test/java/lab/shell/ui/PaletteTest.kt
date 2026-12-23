package lab.shell.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import lab.shell.document.ColourRoles
import lab.shell.document.ArtPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The colours the Shell draws with, made once from a Theme's Colour Roles. */
class PaletteTest {

    @Test
    fun `the built-in shell roles give the colours the Shell had before Themes`() {
        val palette = Palette(ColourRoles.Shell)

        assertEquals(Color(0xFF0B0B0F), palette.ink)
        assertEquals(Color.White, palette.text)
        assertEquals(Color.White, palette.accent)
        assertEquals(Color.White, palette.glass)
    }

    @Test
    fun `a role is read as an opaque colour from its RRGGBB value`() {
        val palette = Palette(ColourRoles.Shell.copy(accent = "#7aa2F7"))

        assertEquals(Color(0xFF7AA2F7), palette.accent)
    }

    @Test
    fun `a role whose value isn't RRGGBB is drawn with the built-in shell role's colour`() {
        val palette = Palette(ColourRoles.Shell.copy(ink = "#12345", text = "tokyo", accent = "#GG0000"))

        assertEquals(Color(0xFF0B0B0F), palette.ink)
        assertEquals(Color.White, palette.text)
        assertEquals(Color.White, palette.accent)
    }

    @Test
    fun `a Theme's swatches are its Colour Roles, in their order`() {
        val roles = ColourRoles(
            ink = "#000001", text = "#000002", textDim = "#000003", accent = "#000004", glass = "#000005",
            green = "#000006", red = "#000007", yellow = "#000008",
        )

        assertEquals((1L..8L).map { Color(0xFF000000 + it) }, Palette(roles).swatches)
    }

    @Test
    fun `a Theme whose text is darker than its ink is light, and the built-in shell is not`() {
        assertEquals(true, Palette(CatppuccinLatte).isLight)
        assertEquals(false, Palette(ColourRoles.Shell).isLight)
    }

    @Test
    fun `in a dark Theme a spine's scrim darkens even white artwork to 4,5 to 1 against text`() {
        // Worked by hand: white text has 4.5:1 on a grey of up to #767676, which is white taken 56% of the way to #0B0B0F.
        assertEquals(0.56f, Palette(ColourRoles.Shell).spineScrimAlpha)
    }

    @Test
    fun `in a light Theme a spine's scrim lifts even black artwork to 4,5 to 1 against text`() {
        // Worked by hand: #4C4F69 has 4.54:1 on black taken 81% of the way to #EFF1F5, and under 4.5:1 at 80%.
        assertEquals(0.81f, Palette(CatppuccinLatte).spineScrimAlpha)
    }

    @Test
    fun `in a light Theme whose text falls short of 4,5 to 1 even on ink, the scrim is all ink`() {
        // #959595 on white is about 3:1.
        assertEquals(1f, Palette(ColourRoles.Shell.copy(ink = "#FFFFFF", text = "#959595")).spineScrimAlpha)
    }

    @Test
    fun `buttons stand out from ink also in a Theme whose glass is near its ink, and leave text readable`() {
        val tokyoNight = Palette(ColourRoles.Shell.copy(ink = "#1A1B26", text = "#A9B1D6", glass = "#32344A"))

        for (palette in listOf(tokyoNight, Palette(ColourRoles.Shell))) {
            val button = palette.panel.compositeOver(palette.ink).luminance() + 0.05f
            assertTrue(button / (palette.ink.luminance() + 0.05f) >= 1.29f)
            assertTrue((palette.text.luminance() + 0.05f) / button >= 4.5f)
        }
    }

    @Test
    fun `dim text has 4,5 to 1 on the Sidebar and on buttons over a Backdrop of any artwork, in every Theme that comes with the Shell`() {
        // As the Shell resolves them.
        val tokyoNight = ColourRoles.Shell.copy(ink = "#1A1B26", text = "#A9B1D6", textDim = "#9198B9", accent = "#7AA2F7", glass = "#32344A")
        val latte = CatppuccinLatte.copy(textDim = "#565972", accent = "#1E66F5", glass = "#BCC0CC")

        for ((roles, art) in listOf(ColourRoles.Shell to ArtPalette.Shell, tokyoNight to ArtPalette.of(tokyoNight), latte to ArtPalette.of(latte))) {
            val palette = Palette(roles)
            for (colour in listOf(0xFFFFFF, 0xF7D23C, 0x2A6FD6, 0xE8452C, 0x000000)) {
                val backdrop = Color(0xFF000000 or art.onBackdrop(colour).toLong())
                for (under in listOf(backdrop, palette.sidebar.compositeOver(backdrop), palette.panel.compositeOver(backdrop))) {
                    val (dark, light) = listOf(palette.textDim.luminance(), under.luminance()).sorted()
                    assertTrue("${roles.ink} over $colour", (light + 0.05f) / (dark + 0.05f) >= 4.45f)
                }
            }
        }
    }

    private companion object {
        /** Catppuccin Latte's ink and text, as the Shell resolves them. */
        val CatppuccinLatte = ColourRoles.Shell.copy(ink = "#EFF1F5", text = "#4C4F69")
    }
}
