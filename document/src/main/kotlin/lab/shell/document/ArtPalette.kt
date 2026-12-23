package lab.shell.document

import kotlin.math.floor

/**
 * The colours a Theme's artwork is drawn in, each `0xRRGGBB`: its [ink], which Backdrops are taken towards, and the
 * gradients of generated art. [digest] names them, so artwork links change with them.
 */
class ArtPalette private constructor(
    val ink: Int,
    /** Where generated art for an item with none of its own (a Launch Tile or a Continue Watching item) starts from. */
    private val titledArt: TitledArtColours,
    /** The generated Default Artwork's gradient, for a Theme with no Theme Background. */
    val defaultGradient: Pair<Int, Int>,
    /** The least that Backdrops are taken towards [ink], from 0 to 1. */
    private val backdropInk: Double,
    /** The Theme's quieter text, the hardest to read on a Backdrop. */
    private val textDim: Int,
) {
    /** The contrast [textDim] is to have on a Backdrop: the usual minimum, or most of what it has on [ink] if that's less. */
    private val textContrast = minOf(4.5, 0.9 * contrast(relativeLuminance(textDim), relativeLuminance(ink)))
    private val textLuminance = relativeLuminance(textDim)
    private val textBrightness = brightness(textDim)
    private val lightInk = brightness(ink) > textBrightness

    /**
     * The colour [art] has on a Backdrop: taken [backdropInk] of the way to [ink], and further where [textDim] wouldn't
     * read on that. So a bright part of the artwork is toned down as far as it needs, and the rest keeps its colour. It's
     * asked for every pixel, by a TV's slow processor, so it makes no objects.
     */
    fun onBackdrop(art: Int): Int {
        var amount = backdropInk
        while (amount < 1) {
            val toned = mix(art, ink, amount)
            if ((brightness(toned) > textBrightness) == lightInk && contrast(textLuminance, relativeLuminance(toned)) >= textContrast) return toned
            amount += 0.01
        }
        return ink
    }

    val digest: ByteArray = sha256(((listOf(ink) + defaultGradient.toList()).hex() + ";" + titledArt.name + ";$backdropInk;${hex(textDim)};${ArtworkImages.TILE_WIDTH}").toByteArray())

    /** The gradient of generated art for the item titled [title]: the same for the same title, and different for most. */
    fun gradient(title: String): Pair<Int, Int> = titledArt.gradient(title.hashCode().toLong() and 0xFFFFFFFFL, ink)

    /** The colour generated art for a titled item starts from, picked by its title. */
    private sealed interface TitledArtColours {
        /** Names these colours, in the palette's [digest]. */
        val name: String

        /** The gradient of generated art whose title hashes to [hash] (0 to 2³² − 1), in a palette with [ink]. */
        fun gradient(hash: Long, ink: Int): Pair<Int, Int>

        /** Any hue, as the Shell always had. */
        data object TitleHues : TitledArtColours {
            override val name = "hues"

            override fun gradient(hash: Long, ink: Int): Pair<Int, Int> {
                val hue = hash / 4294967296f
                return hsb(hue, 0.65f, 0.75f) to hsb((hue + 0.12f) % 1f, 0.8f, 0.3f)
            }
        }

        /** One of a Theme's [colours], running towards its ink. */
        class FromTheme(private val colours: List<Int>) : TitledArtColours {
            override val name = colours.hex()

            override fun gradient(hash: Long, ink: Int): Pair<Int, Int> {
                val from = colours[(hash % colours.size).toInt()]
                return from to mix(from, ink, 0.7)
            }
        }
    }

    companion object {
        /** As the prototype tuned it on the TV. */
        private const val DARK_BACKDROP_INK = 0.45

        /** Artwork is mostly dark, so a light Theme's Backdrops go further, for its dark text to read over them. */
        private const val LIGHT_BACKDROP_INK = 0.8

        private fun brightness(colour: Int) = 0.2126 * colour.red + 0.7152 * colour.green + 0.0722 * colour.blue

        /** The `shell` Theme's: its near-black, title hues and a quiet slate blue, as the Shell always had. */
        val Shell = ArtPalette(
            ink = 0x0B0B0F,
            titledArt = TitledArtColours.TitleHues,
            defaultGradient = 0x4A556E to 0x1A1E2A,
            backdropInk = DARK_BACKDROP_INK,
            textDim = colour(ColourRoles.Shell.textDim),
        )

        /**
         * The palette of a Theme with [roles]: generated art for titled items starts from its accent, green, red and
         * yellow and runs towards its ink; generated Default Artwork is its accent, mostly sunk into its ink.
         */
        fun of(roles: ColourRoles): ArtPalette {
            val ink = colour(roles.ink)
            val accent = colour(roles.accent)
            return ArtPalette(
                ink = ink,
                titledArt = TitledArtColours.FromTheme(
                    listOf(roles.accent, roles.green, roles.red, roles.yellow).distinct().map(::colour),
                ),
                defaultGradient = mix(ink, accent, 0.35) to mix(ink, accent, 0.1),
                backdropInk = if (brightness(ink) > brightness(colour(roles.text))) LIGHT_BACKDROP_INK else DARK_BACKDROP_INK,
                textDim = colour(roles.textDim),
            )
        }

        /** A Colour Role's [value], checked to be `#RRGGBB`. */
        private fun colour(value: String) = checkNotNull(ColourRoles.rgb(value)) { "$value isn't a #RRGGBB colour" }

        private fun hex(colour: Int) = "#%06X".format(colour)

        private fun List<Int>.hex() = joinToString(",") { "%06X".format(it) }
    }
}

/** [a] moved [amount] (0 to 1) of the way towards [b]. */
internal fun mix(a: Int, b: Int, amount: Double): Int {
    val red = (a.red + (b.red - a.red) * amount).toInt().coerceIn(0, 255)
    val green = (a.green + (b.green - a.green) * amount).toInt().coerceIn(0, 255)
    val blue = (a.blue + (b.blue - a.blue) * amount).toInt().coerceIn(0, 255)
    return rgb(red, green, blue)
}

private val Int.red get() = (this shr 16) and 0xFF
private val Int.green get() = (this shr 8) and 0xFF
private val Int.blue get() = this and 0xFF

private fun rgb(red: Int, green: Int, blue: Int) = (red shl 16) or (green shl 8) or blue

/** The colour of this hue, saturation and brightness, each from 0 to 1, exactly as `java.awt.Color.getHSBColor`, which Android lacks. */
internal fun hsb(hue: Float, saturation: Float, brightness: Float): Int {
    val h = (hue - floor(hue)) * 6
    val f = h - floor(h)
    fun channel(value: Float) = (value * 255 + 0.5f).toInt()
    val v = channel(brightness)
    val p = channel(brightness * (1 - saturation))
    val q = channel(brightness * (1 - saturation * f))
    val t = channel(brightness * (1 - saturation * (1 - f)))
    return when (h.toInt()) {
        0 -> rgb(v, t, p)
        1 -> rgb(q, v, p)
        2 -> rgb(p, v, t)
        3 -> rgb(p, q, v)
        4 -> rgb(t, p, v)
        else -> rgb(v, p, q)
    }
}
