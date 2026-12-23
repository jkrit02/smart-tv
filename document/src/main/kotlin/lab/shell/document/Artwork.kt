package lab.shell.document

import java.security.MessageDigest

/** Source art as the platform holds it ([A]), and the digest of its file's bytes, which names it. */
class DecodedArt<A : Any>(val digest: ByteArray, val image: A)

/**
 * What one item's artwork is made from: its title and, if it has any, its source art. No title means the Default
 * Artwork, whose source art is the Theme Background.
 */
class ArtworkSource<A : Any>(val title: String?, val art: DecodedArt<A>?) {
    /** Adds what names this source, its title and its source art's digest, to [digest]. */
    internal fun digestInto(digest: MessageDigest) {
        if (title == null) digest.update(0) else digest.update(byteArrayOf(1) + title.toByteArray() + 0)
        art?.let { digest.update(byteArrayOf(1) + it.digest) } ?: digest.update(0)
    }
}

/** One item's artwork, made from its [source] in a Theme's [palette], with an [upright] tile image for a [Poster]. [ArtworkImages] draws it. */
class ThemedArtwork<A : Any>(val source: ArtworkSource<A>, val palette: ArtPalette, private val upright: Boolean = false) {

    /** Names the artwork by everything it's made from, so a change to any of them, the Theme too, changes its links. */
    val id: String = run {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(RENDERING_VERSION.toByte())
        source.digestInto(digest)
        digest.update(palette.digest)
        digest.digest().take(8).joinToString("") { "%02x".format(it) }
    }

    /** What the home document links its images by: a name for each. */
    val links get() = Artwork(tile = "/artwork/$id/${if (upright) POSTER else TILE}", backdrop = "/artwork/$id/$BACKDROP")

    companion object {
        const val TILE = "tile.png"
        const val POSTER = "poster.png"
        const val BACKDROP = "backdrop.png"

        /** Bump when [ArtworkImages] draws differently, so the images a TV has kept are made again. */
        private const val RENDERING_VERSION = 2
    }
}

fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
