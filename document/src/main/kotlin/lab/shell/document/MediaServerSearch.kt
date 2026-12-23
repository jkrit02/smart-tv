package lab.shell.document

/** A movie or show Search found on the Media Server. */
data class FoundItem(
    val mediaItemId: MediaItemId,
    val title: String,
    /** E.g. "Movie · 2014". */
    val detail: String,
    /** The show it is, if it is one. */
    val show: MediaItemId? = null,
)

/**
 * The movies and shows on [settings]' Media Server whose title matches [term], best match first, asked for through [http]. It
 * blocks, and throws if it can't be asked.
 */
fun searchMediaServer(settings: MediaServerSettings, http: HttpGet, term: String): List<FoundItem> =
    mediaServer(settings, http).search(term).map {
        val kind = if (it.type == MediaItemType.Series) "Show" else "Movie"
        FoundItem(MediaItemId(it.id), it.name, listOfNotNull(kind, it.year).joinToString(" · "), it.show)
    }
