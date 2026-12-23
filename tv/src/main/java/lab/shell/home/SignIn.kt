package lab.shell.home

/** How connecting to a Media Server is going. */
sealed interface SignIn {
    /** Reaching the server, or plex.tv. */
    data object Reaching : SignIn

    /** The viewer is to enter [code] under Quick Connect in Jellyfin, signed in to [server] on another device. */
    data class Approve(val server: String, val code: String) : SignIn

    /** The viewer is to enter [code] at plex.tv/link, signed in to Plex on another device. */
    data class ApproveAtPlex(val code: String) : SignIn

    /** The viewer is signed in to Plex, and is to choose which of the [servers] they may use. */
    data class ChoosePlexServer(val servers: List<PlexServer>) : SignIn

    data class Connected(val connection: MediaServerConnection) : SignIn

    /** [reason] is a few words for the viewer. */
    data class Failed(val reason: String) : SignIn
}

/** What there is to say of this TV as it asks to sign in, fit for a header, which can't hold quotes or anything but ASCII. */
internal fun String.forHeader() = filter { it in ' '..'~' && it != '"' }
