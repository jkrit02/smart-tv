package lab.shell.tv

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.tv.TvContract
import android.net.Uri
import android.provider.Settings
import android.util.Log
import lab.shell.document.Destination
import lab.shell.document.MediaItemId
import lab.shell.document.MediaServerKind
import lab.shell.document.PackageName
import lab.shell.home.MediaServerConnection

/** Performs the action a Launch Tile names, opening its destination full-screen. */
fun open(context: Context, destination: Destination) {
    val intent = when (destination) {
        is Destination.App -> launchIntent(context.packageManager, destination.packageName)
        // Resolves to the vendor's TV centre, which switches to the Input.
        is Destination.Input -> Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(destination.inputId.value))
    }
    if (intent == null) {
        Log.w(TAG, "Nothing to open for $destination")
        return
    }
    start(context, intent, destination.toString())
}

/**
 * Opens the page of [item], such as a Continue Watching item or a Poster's movie or series, in the App of [server], which has
 * its Resume button. [show] is the series it is or is an episode of, if any.
 */
fun openInMediaApp(context: Context, server: MediaServerConnection, item: MediaItemId, show: MediaItemId?) {
    val intent = when (server.kind) {
        // The Jellyfin App's only entry point for an item from outside is its exported StartupActivity, given the item id as
        // the `ItemId` extra; nothing it exports resumes playback directly.
        MediaServerKind.Jellyfin -> Intent()
            .setComponent(ComponentName(JELLYFIN_PACKAGE, "$JELLYFIN_PACKAGE.ui.startup.StartupActivity"))
            .putExtra("ItemId", item.value)
        MediaServerKind.Plex -> {
            val version = try {
                context.packageManager.getPackageInfo(PLEX_PACKAGE, 0).versionName
            } catch (e: PackageManager.NameNotFoundException) {
                null
            }
            Intent(Intent.ACTION_VIEW, Uri.parse(plexLink(server.serverId, item, show, version.orEmpty()))).setPackage(PLEX_PACKAGE)
        }
    }
    start(context, intent, "${server.kind.title} item ${item.value}")
}

/**
 * The link that opens the page of [item] on the server [serverId] in the Plex App of [version], e.g. `2026.20.0`. Plex
 * documents none. Its App was remade in 2026.19: since then it ignores the links it knew before and opens its own home screen,
 * and it's only known to take a movie's or a [show]'s page, so an episode opens its show's.
 */
internal fun plexLink(serverId: String, item: MediaItemId, show: MediaItemId?, version: String): String {
    val (year, release) = version.split('.').map { it.toIntOrNull() ?: 0 }.let { it.first() to (it.getOrNull(1) ?: 0) }
    val remade = year > 2026 || year == 2026 && release >= 19
    fun page(id: MediaItemId) = "/library/metadata/${id.value}"
    return when {
        !remade -> "plex://server://$serverId/com.plexapp.plugins.library${page(item)}"
        show != null -> "plex://libraries/$serverId/unmatched/tv/${page(show).replace("/", "%2F")}"
        else -> "plex://libraries/$serverId/unmatched/${page(item).replace("/", "%2F")}"
    }
}

/** Starts [intent] full-screen, or logs that [what], a description of what it opens, couldn't be opened. */
private fun start(context: Context, intent: Intent, what: String) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "Couldn't open $what", e)
    }
}

/**
 * How to open an App: its TV entry point, else its phone-style one. The TV's Settings App has neither,
 * so it opens through the settings intent, kept to that package.
 */
private fun launchIntent(pm: PackageManager, app: PackageName): Intent? =
    pm.getLeanbackLaunchIntentForPackage(app.value)
        ?: pm.getLaunchIntentForPackage(app.value)
        ?: Intent(Settings.ACTION_SETTINGS).setPackage(app.value).takeIf { pm.resolveActivity(it, 0) != null }

private const val JELLYFIN_PACKAGE = "org.jellyfin.androidtv"
private const val PLEX_PACKAGE = "com.plexapp.android"
private const val TAG = "Shell"
