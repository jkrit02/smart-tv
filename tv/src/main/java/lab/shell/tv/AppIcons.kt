package lab.shell.tv

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lab.shell.document.PackageName
import lab.shell.screen.InstalledApp

/**
 * The Apps' own icons, [sizePx] square, kept loaded so the Apps Section never waits for one. Read as Compose state, and used
 * from the main thread.
 */
class AppIcons(private val pm: PackageManager, private val sizePx: Int) {
    /** An App's icon, or null for one that has none, as it was when the App was last updated at [updated]. */
    private class Loaded(val updated: Long, val icon: ImageBitmap?)

    private val loaded = mutableStateMapOf<PackageName, Loaded>()

    /** The icon of [app], or null while it isn't loaded, or if it has none. */
    fun of(app: PackageName): ImageBitmap? = loaded[app]?.icon

    /** Loads the icons of [apps] that are new or were updated, off the main thread, and forgets those of Apps that are gone. */
    suspend fun load(apps: List<InstalledApp>) {
        val names = apps.map { it.packageName }
        loaded.keys.retainAll(names.toSet())
        for (name in names) {
            val before = loaded[name]?.updated
            val now = withContext(Dispatchers.Default) { read(name, before) } ?: continue
            loaded[name] = now
        }
    }

    /** What [app] has now, or null if that's what was loaded [before] or the App is gone. */
    private fun read(app: PackageName, before: Long?): Loaded? = try {
        val updated = pm.getPackageInfo(app.value, 0).lastUpdateTime
        if (updated == before) null else Loaded(updated, draw(app))
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    /** The icon the TV itself uses for [app]. With none, the TV would make do with a green robot, which says nothing. */
    private fun draw(app: PackageName): ImageBitmap? {
        val launched = (pm.getLeanbackLaunchIntentForPackage(app.value) ?: pm.getLaunchIntentForPackage(app.value))
            ?.let { pm.resolveActivity(it, 0) }?.activityInfo
        val info = launched ?: pm.getApplicationInfo(app.value, 0)
        if ((launched?.iconResource ?: info.icon) == 0) return null
        // An App's icon is whatever that App ships: one that can't be drawn must not take the Shell down.
        return try {
            val drawable = info.loadIcon(pm)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            // The whole icon, centred, whatever its shape.
            val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: sizePx
            val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: sizePx
            val scale = sizePx / maxOf(width, height).toFloat()
            val w = (width * scale).toInt()
            val h = (height * scale).toInt()
            drawable.setBounds((sizePx - w) / 2, (sizePx - h) / 2, (sizePx + w) / 2, (sizePx + h) / 2)
            drawable.draw(Canvas(bitmap))
            bitmap.asImageBitmap().also { it.prepareToDraw() }
        } catch (e: Exception) {
            Log.w("Shell", "No icon for ${app.value}", e)
            null
        }
    }
}
