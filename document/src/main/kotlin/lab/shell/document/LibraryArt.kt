package lab.shell.document

/** One movie's or series' wide art, sharp, for the Screensaver: its [title] and the image as Jellyfin sent it. */
class LibraryPicture(val title: String, val bytes: ByteArray)

/**
 * Art from the Jellyfin library of [settings]' user, one movie or series after another, in an order Jellyfin shuffles. Only
 * what that user may see is in it. Jellyfin is asked through [http], and only when a picture is asked for; [warn] is told,
 * for the log, of whatever it couldn't give. It's used from one thread at a time.
 */
class LibraryArt(settings: JellyfinSettings, http: HttpGet, private val warn: (String) -> Unit) {
    private val userId = settings.userId
    private val jellyfin = Jellyfin(settings, http)

    /** What's still to come of the last list Jellyfin gave. */
    private val coming = ArrayDeque<JellyfinItem>()

    /** The next picture, or null if the library has none or Jellyfin can't be reached. It blocks. */
    fun next(): LibraryPicture? {
        repeat(TRIES) {
            val item = try {
                if (coming.isEmpty()) coming += jellyfin.anyWithBackdrops(userId)
                coming.removeFirstOrNull() ?: return null
            } catch (e: Exception) {
                warn("Couldn't read the library from Jellyfin: $e")
                return null
            }
            val image = item.art ?: return@repeat
            try {
                return LibraryPicture(item.name, jellyfin.image(image, maxWidth = FULL_SCREEN_WIDTH))
            } catch (e: Exception) {
                warn("Couldn't fetch $image from Jellyfin: $e")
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
