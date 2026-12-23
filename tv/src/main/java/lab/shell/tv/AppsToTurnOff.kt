package lab.shell.tv

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.util.Log
import android.view.inputmethod.InputMethodManager
import lab.shell.document.PackageName
import lab.shell.screen.AppToTurnOff
import lab.shell.screen.InstalledApp

/** What tells whether the TV needs an App; see [isNeeded]. */
internal data class AppFacts(
    val packageName: String,
    /** Signed as the TV's own system is. */
    val isPartOfSystem: Boolean = false,
    /** It runs as the system, or the TV keeps it running at all times. */
    val runsAsSystem: Boolean = false,
    /** What the TV uses it for: its home screen, settings, keyboard, Inputs or tuner. */
    val hasRole: Boolean = false,
)

/**
 * Whether the TV may need this App to work, so that the Shell doesn't offer to turn it off (ADR-0014). The TV's own page for an
 * App refuses only its system's and its home screen's. It errs towards needed: an App left out can still be turned off in the
 * TV's settings.
 */
internal fun AppFacts.isNeeded() =
    isPartOfSystem || runsAsSystem || hasRole || packageName in NEEDED || NEEDED_FAMILIES.any(packageName::startsWith)

/** Needed on any TV that has them, though nothing about them says so. */
private val NEEDED = setOf(
    "com.android.vending", // the Play Store
    "com.google.android.gms", // Google Play Services
    "com.google.android.gsf",
    "com.google.android.webview",
    "com.android.webview",
    "com.android.chrome", // shows web pages inside other Apps on some Androids
    "com.google.android.katniss", // voice, from the remote's button and in the keyboard
    "com.google.android.tv", // live TV
)

private val NEEDED_FAMILIES = listOf(
    "com.google.android.tv.remote", // the remote
    "com.google.android.tungsten", // setting the TV up
    "com.google.android.inputmethod",
    "com.google.android.apps.tv.launcherx",
    "com.google.android.tvlauncher",
    "com.google.android.leanbacklauncher",
)

/**
 * The Apps that the viewer may want to turn off or remove, with those already turned off: the ones that can be opened, also those
 * made for phones, which the TV itself does not list, less those it may need.
 */
fun appsToTurnOff(context: Context): List<AppToTurnOff> {
    val pm = context.packageManager
    val inUse = packagesWithRole(context)
    return listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
        .flatMap { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), PackageManager.MATCH_DISABLED_COMPONENTS) }
        .map { it.activityInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName }
        .filterNot { found ->
            val app = found.applicationInfo
            AppFacts(
                app.packageName,
                isPartOfSystem = pm.checkSignatures("android", app.packageName) == PackageManager.SIGNATURE_MATCH,
                runsAsSystem = app.uid < Process.FIRST_APPLICATION_UID || app.has(ApplicationInfo.FLAG_PERSISTENT),
                hasRole = app.packageName in inUse,
            ).isNeeded()
        }
        // One whose way in alone is off isn't an App that was turned off: the TV wouldn't list it either.
        .filter { !it.applicationInfo.enabled || it.enabled }
        .map {
            val app = it.applicationInfo
            AppToTurnOff(
                InstalledApp(PackageName(app.packageName), app.loadLabel(pm).toString()),
                isOff = !app.enabled, cameWithTv = app.has(ApplicationInfo.FLAG_SYSTEM),
            )
        }
}

private fun ApplicationInfo.has(flag: Int) = flags and flag != 0

/** The Apps that are the TV's home screens, settings, keyboards, HDMI ports and tuners, and that switch to those. */
private fun packagesWithRole(context: Context): Set<String> {
    val pm = context.packageManager
    val answering = listOf(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
        Intent(Settings.ACTION_SETTINGS),
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
        // What an Input is opened with: turned off, no Input would open.
        Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput("any")),
        Intent(Intent.ACTION_VIEW, TvContract.buildChannelUri(1)),
    ).flatMap { pm.queryIntentActivities(it, PackageManager.MATCH_DISABLED_COMPONENTS) }.map { it.activityInfo.packageName }
    val keyboards = context.getSystemService(InputMethodManager::class.java)?.inputMethodList.orEmpty().map { it.packageName }
    // An App that streams channels of its own, such as Pluto TV, is an Input too, of type "other".
    val inputs = context.getSystemService(TvInputManager::class.java)?.tvInputList.orEmpty()
        .filter { it.isPassthroughInput || it.type != TvInputInfo.TYPE_OTHER }.map { it.serviceInfo.packageName }
    return (answering + keyboards + inputs).toSet()
}

/** Opens the TV's own page about [app], which has the buttons to disable, enable and uninstall it: no App can do that itself. */
fun openAppDetails(context: Context, app: PackageName) {
    val page = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.value, null))
    try {
        context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Log.w("Shell", "No page for ${app.value}: $e")
        openTvSettings(context)
    }
}
