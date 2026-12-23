package lab.shell.tv

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import lab.shell.MainActivity
import lab.shell.screen.HomeButton
import lab.shell.screen.HomeOpens
import lab.shell.screen.TvHomeScreen

private fun homeIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

/**
 * Opens the Shell from outside it, the same way as the Home button does. Android keeps a home screen apart from other Apps, so
 * a Shell opened the other way stays open, unseen, beside the one Home opens, and takes twice the memory.
 */
fun openShell(context: Context) = context.startActivity(
    // Named, it wouldn't be opened as a home screen.
    if (opensAsHome(homeButton(context).opens)) homeIntent().setPackage(context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    else Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClass(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
)

/** Whether the Shell is opened as a home screen where Home opens [opens]: [HomeButtonService] opens it as any App. */
internal fun opensAsHome(opens: HomeOpens) = opens == HomeOpens.ShellAsHome

/** What the Home button opens now. */
fun homeButton(context: Context): HomeButton {
    val home = context.packageManager.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
    val opens = when {
        home?.packageName == context.packageName -> HomeOpens.ShellAsHome
        HomeButtonSwitch.isOn(context) -> HomeOpens.ShellByService
        else -> HomeOpens.TvHome
    }
    return HomeButton(
        opens, tvHome(context)?.let { TvHomeScreen(it.packageName, turnedOff = !it.applicationInfo.enabled) },
        hasAccessibilityLink = isAnswered(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)),
        mayBeRefused = mayBeRefused(context),
    )
}

/**
 * The TV's own home screen, whoever made the TV: the home screen that came with it, or null if there's none. One that's
 * turned off counts only if there's no other. A TV's setup, which is a home screen until the TV is set up, never does: only
 * its activity is turned off, not its App.
 */
private fun tvHome(context: Context): ActivityInfo? {
    val pm = context.packageManager
    fun homes(flags: Int) = pm.queryIntentActivities(homeIntent(), flags)
        // Android's stand-in for when there's no home screen has a priority below 0.
        .filter { it.priority >= 0 && it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
        .sortedByDescending { it.priority }
        .map { it.activityInfo }
    return homes(0).firstOrNull() ?: homes(PackageManager.MATCH_DISABLED_COMPONENTS).firstOrNull { !it.applicationInfo.enabled }
}

/** The activity that the TV's own home screen is, as Android names it when it comes up, or null if it's turned off. */
internal fun tvHomeActivity(context: Context): ComponentName? =
    tvHome(context)?.takeIf { it.applicationInfo.enabled }?.let { ComponentName(it.packageName, it.targetActivity ?: it.name) }

/** Opens the TV's own home screen, over the Shell. */
fun openTvHome(context: Context) {
    val home = tvHome(context) ?: return
    startFirst(context, homeIntent().setComponent(ComponentName(home.packageName, home.name)))
}

/** Opens the TV's page about its own home screen, which has the button that enables it again. */
fun openTvHomeDetails(context: Context) {
    val home = tvHome(context) ?: return
    startFirst(
        context,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", home.packageName, null)),
        Intent(Settings.ACTION_SETTINGS),
    )
}

/** Opens the TV's accessibility settings, or the TV's Settings if it won't open those directly. */
fun openAccessibilitySettings(context: Context) =
    startFirst(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), Intent(Settings.ACTION_SETTINGS))

fun openTvSettings(context: Context) = startFirst(context, Intent(Settings.ACTION_SETTINGS))

/**
 * Whether Android may keep the Shell from having an accessibility service on, which since Android 13 it does to Apps installed from a
 * file. An App can't ask whether it's kept from it: only the system may.
 */
private fun mayBeRefused(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    val source = context.packageManager.getInstallSourceInfo(context.packageName).packageSource
    return source == PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE || source == PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE
}

/** Whether the TV opens anything for [intent]: for settings it doesn't have, Android TV has a stub that does nothing. */
private fun isAnswered(context: Context, intent: Intent): Boolean {
    val answers = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
    return answers != null && !answers.packageName.endsWith("frameworkpackagestubs")
}

/** Starts the first of [intents] that the TV has something for. */
private fun startFirst(context: Context, vararg intents: Intent) {
    for (intent in intents) {
        if (!isAnswered(context, intent)) continue
        try {
            return context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Log.w("Shell", "Couldn't open $intent: $e")
        } catch (e: SecurityException) {
            Log.w("Shell", "Couldn't open $intent: $e")
        }
    }
}
