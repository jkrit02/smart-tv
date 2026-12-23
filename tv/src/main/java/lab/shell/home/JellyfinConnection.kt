package lab.shell.home

import android.content.Context
import android.content.SharedPreferences

/**
 * The Jellyfin the TV is connected to, and as whom. Its [token] is the one credential the TV holds
 * (ADR-0006): it's the user's own, and Jellyfin's Dashboard can revoke it.
 */
data class JellyfinConnection(val url: String, val serverName: String, val userId: String, val userName: String, val token: String) {
    /** Leaves the token out, so it can't end up in a log. */
    override fun toString() = "JellyfinConnection($url, $serverName, $userName)"
}

/** Keeps the Jellyfin connection on the TV, until the viewer disconnects it. */
class JellyfinConnectionStore(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("jellyfin", Context.MODE_PRIVATE))

    fun load(): JellyfinConnection? {
        fun kept(key: String) = prefs.getString(key, null)
        return JellyfinConnection(
            url = kept(URL) ?: return null,
            serverName = kept(SERVER_NAME) ?: return null,
            userId = kept(USER_ID) ?: return null,
            userName = kept(USER_NAME) ?: return null,
            token = kept(TOKEN) ?: return null,
        )
    }

    /** Keeps [connection] in place of the one before, or with null forgets it, token and all. */
    fun save(connection: JellyfinConnection?) {
        val editor = prefs.edit().clear()
        if (connection != null) {
            editor.putString(URL, connection.url).putString(SERVER_NAME, connection.serverName)
                .putString(USER_ID, connection.userId).putString(USER_NAME, connection.userName).putString(TOKEN, connection.token)
        }
        editor.apply()
    }

    private companion object {
        const val URL = "url"
        const val SERVER_NAME = "server-name"
        const val USER_ID = "user-id"
        const val USER_NAME = "user-name"
        const val TOKEN = "token"
    }
}
