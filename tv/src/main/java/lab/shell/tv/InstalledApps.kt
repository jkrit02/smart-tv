package lab.shell.tv

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.provider.Settings
import lab.shell.document.PackageName
import lab.shell.screen.InstalledApp

/**
 * The Apps the TV lists on its own home screen, plus the TV's Settings App, which the TV doesn't list
 * there but the Apps Section must include. The Shell leaves itself out.
 */
fun installedApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
    val listed = pm.queryIntentActivities(query, 0).map { it.activityInfo }
    return (listed + listOfNotNull(settingsApp(pm)))
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .map { InstalledApp(PackageName(it.packageName), it.loadLabel(pm).toString()) }
}

/** The App the TV opens for its Settings, found from the settings intent. */
private fun settingsApp(pm: PackageManager): ActivityInfo? =
    pm.resolveActivity(Intent(Settings.ACTION_SETTINGS), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
