package lab.shell.document

/** One movie's or series' wide art, sharp, for the Screensaver: its [title] and the image as the Media Server sent it. */
class LibraryPicture(val title: String, val bytes: ByteArray)

/**
 * Art from the library of [settings]' user, one movie or series after another, in an order their Media Server shuffles. Only
 * what that user may see is in it. The server is asked through [http], and only when a picture is asked for; [warn] is told,
 * for the log, of whatever it couldn't give. It's used from one thread at a time.
 */
class LibraryArt(settings: MediaServerSettings, http: HttpGet, private val warn: (String) -> Unit) {
    private val server = mediaServer(settings, http, warn)
    private val kind = settings.kind.title

    /** What's still to come of the last list the server gave. */
    private val coming = ArrayDeque<MediaItem>()

    /** The next picture, or null if the library has none or the server can't be reached. It blocks. */
    fun next(): LibraryPicture? {
        repeat(TRIES) {
            val item = try {
                if (coming.isEmpty()) coming += server.anyWithBackdrops()
                coming.removeFirstOrNull() ?: return null
            } catch (e: Exception) {
                warn("Couldn't read the library from $kind: $e")
                return null
            }
            val image = item.art ?: return@repeat
            try {
                return LibraryPicture(item.name, server.image(image, maxWidth = FULL_SCREEN_WIDTH))
            } catch (e: Exception) {
                warn("Couldn't fetch ${image.path.substringBefore('?')} from $kind: $e")
            }
        }
        return null
    }

    private companion object {
        /** How many items may have no image to give before it's left for later. */
        const val TRIES = 3
        const val FULL_SCREEN_WIDTH = 1920
    }
}
