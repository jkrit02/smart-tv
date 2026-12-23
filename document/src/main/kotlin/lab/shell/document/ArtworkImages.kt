package lab.shell.document

/**
 * The platform's own imaging, which draws images it holds as [I]: Android's on the TV, the JDK's in tests. Every image
 * it makes is opaque. Colours are `0xRRGGBB`.
 */
interface Imaging<I : Any> {
    /** The centred part of [image] with the aspect ratio of [width]×[height], scaled to it, filtered, over [ink]. */
    fun cover(image: I, width: Int, height: Int, ink: Int): I

    /** A gradient running from [from] at the top left corner to [to] at the bottom right. */
    fun gradient(width: Int, height: Int, from: Int, to: Int): I

    /** [image] with every pixel passed, as `0xAARRGGBB` in rows, through [change], which changes them in place. */
    fun withPixels(image: I, change: (pixels: IntArray, width: Int, height: Int) -> Unit): I
}

/**
 * Draws the two images of one item's artwork with [imaging], from [source] art or, with none, art generated from the
 * item's [title] (no title: the Default Artwork), in the Theme's [palette].
 *
 * The Shell's GPU affords about two full-screen paints a frame (ADR-0004), so all the expensive work is
 * done here, once, and the Shell only draws the results.
 */
class ArtworkImages<I : Any>(
    private val title: String?,
    private val source: I?,
    private val palette: ArtPalette,
    private val imaging: Imaging<I>,
) {
    /**
     * The sharp tile image. The open item on Home's shelf is 480×270 dp, which is 960×540 px on the TV, so it's
     * drawn there pixel for pixel, for about 2 MB of decoded bitmap on the TV. Only Continue Watching items and
     * Posters draw theirs, so the Shell loads no others.
     */
    fun tile(): I = sharp(TILE_WIDTH, TILE_HEIGHT)

    /** The sharp tile image of a [Poster], upright: 108×162 dp on the TV, so 216×324 px, for about 0.3 MB decoded. */
    fun poster(): I = sharp(POSTER_WIDTH, POSTER_HEIGHT)

    private fun sharp(width: Int, height: Int): I = when {
        source != null -> imaging.cover(source, width, height, palette.ink)
        else -> {
            // A diagonal two-colour gradient whose colours come from the title, so each item looks its own and stays the
            // same; with no title (the Default Artwork), the palette's quiet one that sits behind anything.
            val (from, to) = if (title == null) palette.defaultGradient else palette.gradient(title)
            imaging.gradient(width, height, from, to)
        }
    }

    /**
     * The Backdrop, made from the [tile] image: blurred and taken towards the Theme's ink, so its text
     * reads on all of it ([ArtPalette.onBackdrop]), opaque. It's blurred, so 384×216 (a fifth
     * of 1080p, scaled up on the TV) loses nothing visible and stays a cheap, small texture.
     *
     * The prototype's blur, unchanged in effect: down to 96×54, three horizontal + vertical box-blur
     * passes of radius 4, each pixel then taken towards the ink, then a filtered scale up to the Backdrop's size.
     */
    fun backdrop(tile: I = tile()): I {
        val small = imaging.withPixels(imaging.cover(tile, BLUR_WIDTH, BLUR_HEIGHT, palette.ink)) { pixels, width, height ->
            repeat(3) {
                boxPass(pixels, width, height, 4, horizontal = true)
                boxPass(pixels, width, height, 4, horizontal = false)
            }
            for (i in pixels.indices) pixels[i] = (0xFF shl 24) or palette.onBackdrop(pixels[i])
        }
        return imaging.cover(small, BACKDROP_WIDTH, BACKDROP_HEIGHT, palette.ink)
    }

    companion object {
        const val TILE_WIDTH = 960
        const val TILE_HEIGHT = 540
        const val POSTER_WIDTH = 216
        const val POSTER_HEIGHT = 324
        const val BACKDROP_WIDTH = 384
        const val BACKDROP_HEIGHT = 216
        private const val BLUR_WIDTH = 96
        private const val BLUR_HEIGHT = 54

        private fun boxPass(px: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
            val out = IntArray(px.size)
            val len = if (horizontal) w else h
            val lines = if (horizontal) h else w
            for (l in 0 until lines) {
                for (i in 0 until len) {
                    var red = 0; var green = 0; var blue = 0
                    for (k in -r..r) {
                        val j = (i + k).coerceIn(0, len - 1)
                        val c = if (horizontal) px[l * w + j] else px[j * w + l]
                        red += (c shr 16) and 255; green += (c shr 8) and 255; blue += c and 255
                    }
                    val n = 2 * r + 1
                    out[if (horizontal) l * w + i else i * w + l] =
                        (0xFF shl 24) or ((red / n) shl 16) or ((green / n) shl 8) or (blue / n)
                }
            }
            out.copyInto(px)
        }
    }
}

/**
 * The largest centred part of an image of [imageWidth]×[imageHeight] with the aspect ratio of [width]×[height], for an
 * [Imaging] to cut out.
 */
class CentreCrop(imageWidth: Int, imageHeight: Int, width: Int, height: Int) {
    private val scale = maxOf(width.toDouble() / imageWidth, height.toDouble() / imageHeight)
    val width = (width / scale).toInt().coerceIn(1, imageWidth)
    val height = (height / scale).toInt().coerceIn(1, imageHeight)
    val left = (imageWidth - this.width) / 2
    val top = (imageHeight - this.height) / 2
}
