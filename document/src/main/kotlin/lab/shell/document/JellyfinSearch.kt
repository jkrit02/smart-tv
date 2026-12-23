package lab.shell.document

/** A film or show Search found in Jellyfin. */
data class FoundItem(
    val jellyfinItemId: JellyfinItemId,
    val title: String,
    /** E.g. "Film · 2014". */
    val detail: String,
)

/**
 * The films and shows in [settings]' Jellyfin whose title matches [term], best match first, asked for through [http]. It
 * blocks, and throws if Jellyfin can't be asked.
 */
fun searchJellyfin(settings: JellyfinSettings, http: HttpGet, term: String): List<FoundItem> =
    Jellyfin(settings, http).search(settings.userId, term).map {
        val kind = if (it.type == JellyfinItemType.Series) "Show" else "Film"
        FoundItem(JellyfinItemId(it.id), it.name, listOfNotNull(kind, it.year).joinToString(" · "))
    }
