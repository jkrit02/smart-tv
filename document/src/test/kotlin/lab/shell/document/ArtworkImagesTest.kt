package lab.shell.document

import java.awt.Color
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** What an item's tile image and Backdrop look like, in each Theme. */
class ArtworkImagesTest {
    private val ember = ColourRoles.Shell.copy(ink = "#301000", text = "#F5E6D8", textDim = "#C0A090", accent = "#F0A040", green = "#80C060", red = "#E06050", yellow = "#E0C050")
    private val paper = ColourRoles.Shell.copy(ink = "#FFFFFF", text = "#202020", textDim = "#505050", accent = "#1E66F5")

    private fun solid(colour: Int, width: Int = 640, height: Int = 360) = AwtImaging.gradient(width, height, colour, colour)

    private fun images(title: String?, source: BufferedImage?, roles: ColourRoles) = ArtworkImages(title, source, ArtPalette.of(roles), AwtImaging)

    private fun assertColour(expected: Color, actual: Int, tolerance: Int = 3) {
        val a = Color(actual)
        assertTrue(
            abs(expected.red - a.red) <= tolerance && abs(expected.green - a.green) <= tolerance && abs(expected.blue - a.blue) <= tolerance,
            "expected $expected, was $a",
        )
    }

    private fun Color.isNear(other: Color) = abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue) <= 6

    @Test
    fun `source art fills the tile image, whatever its shape, and the Backdrop has its own size`() {
        val images = images("PlayStation", solid(0xC8141E, width = 1000, height = 700), ember)

        val tile = images.tile()
        assertEquals(960 to 540, tile.width to tile.height)
        assertColour(Color(200, 20, 30), tile.getRGB(0, 0), tolerance = 0)
        assertColour(Color(200, 20, 30), tile.getRGB(959, 539), tolerance = 0)
        assertEquals(384 to 216, images.backdrop().let { it.width to it.height })
    }

    @Test
    fun `a poster is upright, of source art or generated`() {
        for (source in listOf(solid(0xC8141E, width = 320, height = 480), null)) {
            assertEquals(216 to 324, images("Dune", source, ember).poster().let { it.width to it.height })
        }
    }

    @Test
    fun `dark artwork's Backdrop is taken 45 percent towards the Theme's ink`() {
        assertColour(Color(44, 29, 22), images("Jellyfin", solid(0x282828), ember).backdrop().getRGB(192, 108))
        assertColour(Color(38, 38, 40), images("Jellyfin", solid(0x3C3C3C), ColourRoles.Shell).backdrop().getRGB(192, 108))
    }

    @Test
    fun `a light Theme's Backdrop goes at least 80 percent towards its ink`() {
        assertColour(Color(244, 244, 244), images("Jellyfin", solid(0xC8C8C8), paper).backdrop().getRGB(192, 108))
    }

    @Test
    fun `dim text reads on every part of a Backdrop, even of white artwork in a dark Theme or black in a light one`() {
        for (roles in listOf(ColourRoles.Shell, paper)) for (half in listOf(Color.WHITE, Color.BLACK)) {
            val art = solid(0x5A5A5A).apply { createGraphics().apply { color = half; fillRect(0, 0, 320, 360); dispose() } }
            val backdrop = images("Half", art, roles).backdrop()

            val least = (0 until backdrop.width step 8).minOf { x -> contrast(roles.textDim, "#%06X".format(backdrop.getRGB(x, 108) and 0xFFFFFF)) }

            // Scaling up rounds each pixel once more, so it may fall just short of the 4.5 aimed at.
            assertTrue(least > 4.4, "$half on ${roles.ink}: $least")
        }
    }

    @Test
    fun `generated art starts at one of the Theme's colours, and is always the same for a title`() {
        val colours = with(ember) { listOf(accent, green, red, yellow) }.map(Color::decode)
        for (title in listOf("Jellyfin", "YouTube", "Kodi")) {
            val corner = Color(images(title, null, ember).tile().getRGB(0, 0))

            assertTrue(colours.any { it.isNear(corner) }, "$title's art starts at $corner")
            assertEquals(corner, Color(images(title, null, ember).tile().getRGB(0, 0)))
        }
    }

    @Test
    fun `a change of Theme, title or source art changes the artwork's links, and nothing else does`() {
        fun links(title: String?, art: String?, roles: ColourRoles) =
            ThemedArtwork(ArtworkSource(title, art?.let { DecodedArt(sha256(it.toByteArray()), it) }), ArtPalette.of(roles)).links

        val links = links("Jellyfin", "banner", ember)
        assertEquals(links, links("Jellyfin", "banner", ember))
        for (other in listOf(links("Jellyfin", "banner", paper), links("Kodi", "banner", ember), links("Jellyfin", "icon", ember), links("Jellyfin", null, ember))) {
            assertNotEquals(links, other)
        }
    }
}
