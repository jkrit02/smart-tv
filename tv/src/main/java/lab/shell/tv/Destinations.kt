package lab.shell.tv

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.tv.TvContract
import android.provider.Settings
import android.util.Log
import lab.shell.document.Destination
import lab.shell.document.JellyfinItemId
import lab.shell.document.PackageName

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
 * Opens the page of [item], such as a Continue Watching item or a Poster's movie or series, in the Jellyfin App, which has its Resume button. The App's only
 * entry point for an item from outside is its exported StartupActivity, given the item id as the `ItemId`
 * extra; nothing it exports resumes playback directly.
 */
fun openInJellyfin(context: Context, item: JellyfinItemId) {
    val intent = Intent()
        .setComponent(ComponentName(JELLYFIN_PACKAGE, "$JELLYFIN_PACKAGE.ui.startup.StartupActivity"))
        .putExtra("ItemId", item.value)
    start(context, intent, "Jellyfin item ${item.value}")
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
private const val TAG = "Shell"
