package lab.shell.home

import android.content.Context
import android.content.SharedPreferences
import lab.shell.document.MediaServerKind
import lab.shell.document.MediaServerSettings
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The Media Server the TV is connected to, and as whom. Its [token] is the one credential the TV holds
 * (ADR-0006): it's the user's own, and they can revoke it, in Jellyfin's Dashboard or among their Plex account's devices.
 */
data class MediaServerConnection(
    val kind: MediaServerKind,
    val url: String,
    val serverName: String,
    /** The id Jellyfin gives the user, or blank for Plex, which needs none. */
    val userId: String,
    val userName: String,
    val token: String,
    /** What the server calls itself to the Plex App, or blank for Jellyfin, whose App needs none. */
    val serverId: String = "",
) {
    /** How its content is asked for, each answer to come within [timeout]. */
    fun settings(timeout: Duration = 5.seconds) = MediaServerSettings(kind, url, token = token, userId = userId, timeout = timeout)

    /** Leaves the token out, so it can't end up in a log. */
    override fun toString() = "MediaServerConnection($kind, $url, $serverName, $userName)"
}

/** Keeps the connection to the Media Server on the TV, until the viewer disconnects it. */
class MediaServerConnectionStore(private val prefs: SharedPreferences) {
    // Named so by the first Shell to have one, which could only be connected to Jellyfin.
    constructor(context: Context) : this(context.getSharedPreferences("jellyfin", Context.MODE_PRIVATE))

    fun load(): MediaServerConnection? {
        fun kept(key: String) = prefs.getString(key, null)
        return MediaServerConnection(
            // A connection from before there was Plex says nothing of its kind.
            kind = kept(KIND).let { kind -> if (kind == null) MediaServerKind.Jellyfin else MediaServerKind.entries.firstOrNull { it.name == kind } ?: return null },
            url = kept(URL) ?: return null,
            serverName = kept(SERVER_NAME) ?: return null,
            userId = kept(USER_ID) ?: return null,
            userName = kept(USER_NAME) ?: return null,
            token = kept(TOKEN) ?: return null,
            serverId = kept(SERVER_ID).orEmpty(),
        )
    }

    /** Keeps [connection] in place of the one before, or with null forgets it, token and all. */
    fun save(connection: MediaServerConnection?) {
        val editor = prefs.edit().clear()
        if (connection != null) {
            editor.putString(URL, connection.url).putString(SERVER_NAME, connection.serverName)
                .putString(USER_ID, connection.userId).putString(USER_NAME, connection.userName).putString(TOKEN, connection.token)
                .putString(KIND, connection.kind.name).putString(SERVER_ID, connection.serverId)
        }
        editor.apply()
    }

    private companion object {
        const val URL = "url"
        const val SERVER_NAME = "server-name"
        const val USER_ID = "user-id"
        const val USER_NAME = "user-name"
        const val TOKEN = "token"
        const val KIND = "kind"
        const val SERVER_ID = "server-id"
    }
}
