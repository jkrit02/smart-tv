package lab.shell.home

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Keeps the Launch Tiles the viewer chose on the TV, by their keys, in order. */
class LaunchTilesStore(private val prefs: SharedPreferences) {
    // Named so by the first Shell to have them, and kept, so an update forgets no choice.
    constructor(context: Context) : this(context.getSharedPreferences("standalone", Context.MODE_PRIVATE))

    /** The chosen tiles' keys, or null until the viewer chooses. */
    fun load(): List<String>? = prefs.getString(LAUNCH_TILES, null)?.let { json ->
        // kotlinx.serialization's SerializationException is an IllegalArgumentException.
        try { Json.decodeFromString(keys, json) } catch (e: IllegalArgumentException) { null }
    }

    fun save(chosen: List<String>) {
        prefs.edit().putString(LAUNCH_TILES, Json.encodeToString(keys, chosen)).apply()
    }

    private companion object {
        const val LAUNCH_TILES = "launch-tiles"
        val keys = ListSerializer(String.serializer())
    }
}
