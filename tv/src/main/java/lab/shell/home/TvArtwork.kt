package lab.shell.home

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import lab.shell.document.PackageName
import lab.shell.document.ArtworkImages
import lab.shell.document.CentreCrop
import lab.shell.document.DecodedArt
import lab.shell.document.Imaging
import lab.shell.document.ThemedArtwork
import lab.shell.document.sha256
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import java.io.File

/** Source art on the TV: decoded only while artwork is made from it, as the TV has little memory to hold it in. */
fun interface TvArt {
    /** The image, or null if it isn't one after all. */
    fun decode(): Bitmap?
}

/** Artwork drawn with Android's own imaging, on the CPU. */
internal object AndroidImaging : Imaging<Bitmap> {
    private fun opaque(ink: Int) = (0xFF shl 24) or ink

    override fun cover(image: Bitmap, width: Int, height: Int, ink: Int): Bitmap {
        val crop = CentreCrop(image.width, image.height, width, height)
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(opaque(ink))
            val part = Rect(crop.left, crop.top, crop.left + crop.width, crop.top + crop.height)
            drawBitmap(image, part, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return out
    }

    override fun gradient(width: Int, height: Int, from: Int, to: Int): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.DITHER_FLAG)
        paint.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), opaque(from), opaque(to), Shader.TileMode.CLAMP)
        Canvas(out).drawPaint(paint)
        return out
    }

    override fun withPixels(image: Bitmap, change: (pixels: IntArray, width: Int, height: Int) -> Unit): Bitmap {
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        change(pixels, image.width, image.height)
        image.setPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        return image
    }
}

/**
 * The images of the artwork the TV shows, each made once, one at a time and off the main thread, and kept as a
 * file in [folder], named by what it's made from (see [ThemedArtwork.id]). A file not shown for [keptFor] is deleted: not
 * sooner, as a Shell that has just started shows nothing from Jellyfin yet, and a Theme may be chosen again.
 */
class TvArtworkFiles(private val folder: File, private val keptFor: Duration = 7.days) {
    /** The artwork the home document links now, by its id. */
    @Volatile private var shown: Map<String, ThemedArtwork<TvArt>> = emptyMap()
    private val making = Mutex()

    /** Keeps only [artwork], all that the home document links now. */
    fun show(artwork: Collection<ThemedArtwork<TvArt>>) {
        val before = shown.keys
        shown = artwork.associateBy { it.id }
        if (shown.keys != before) {
            val unused = System.currentTimeMillis() - keptFor.inWholeMilliseconds
            folder.listFiles().orEmpty().filter { it.name.substringBefore('-') !in shown && it.lastModified() < unused }.forEach { it.delete() }
        }
    }

    /** The image at [link], one of the links of the artwork shown, or null if it isn't any's or can't be made. */
    suspend fun load(link: String): Bitmap? = withContext(Dispatchers.Default) {
        val (id, image) = link.removePrefix("/artwork/").split('/').takeIf { it.size == 2 } ?: return@withContext null
        val artwork = shown[id] ?: return@withContext null
        val file = File(folder, "$id-${image.substringBefore('.')}")
        // Made one at a time: each needs a few MB while it's made, and the TV has little to spare.
        kept(file) ?: making.withLock { kept(file) ?: make(artwork, image)?.also { keep(it, file) } }
    }

    private fun kept(file: File): Bitmap? = file.takeIf { it.exists() }
        ?.let { BitmapFactory.decodeFile(it.path) }?.also { file.setLastModified(System.currentTimeMillis()) }

    private fun make(artwork: ThemedArtwork<TvArt>, image: String): Bitmap? {
        val source = artwork.source.art?.image?.decode()
        val images = ArtworkImages(artwork.source.title, source, artwork.palette, AndroidImaging)
        return when (image) {
            ThemedArtwork.TILE -> images.tile()
            ThemedArtwork.POSTER -> images.poster()
            ThemedArtwork.BACKDROP -> images.backdrop()
            else -> null
        }
    }

    /** Written aside and moved into place, so a Shell stopped halfway leaves no half an image. */
    private fun keep(image: Bitmap, file: File) {
        try {
            folder.mkdirs()
            val part = File(folder, "${file.name}.part")
            part.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            part.renameTo(file)
        } catch (e: java.io.IOException) {
            // Out of space, most likely: it's made again next time.
            Log.w("Shell", "Couldn't keep ${file.name}: $e")
        }
    }

    private companion object {
        /** JPEG, as a PNG this size takes the TV seconds to write; high enough that a Backdrop's soft fades don't band. */
        const val QUALITY = 95
    }
}

/** The App's banner, or else its icon, as source art, or null if it's gone. A later version of the App may have another. */
fun appArt(context: Context, app: PackageName): DecodedArt<TvArt>? {
    val pm = context.packageManager
    val installed = try {
        pm.getPackageInfo(app.value, 0)
    } catch (e: PackageManager.NameNotFoundException) {
        return null
    }
    return DecodedArt(
        sha256("${app.value}:${installed.lastUpdateTime}".toByteArray()),
        TvArt {
            runCatching {
                val drawable = pm.getLeanbackLaunchIntentForPackage(app.value)?.let(pm::getActivityBanner)
                    ?: pm.getApplicationBanner(app.value) ?: pm.getApplicationIcon(app.value)
                // Banners are 320×180; an icon is as wide as it's high.
                val width = 320
                val height = if (drawable.intrinsicWidth > drawable.intrinsicHeight) 180 else 320
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                    drawable.setBounds(0, 0, width, height)
                    drawable.draw(Canvas(it))
                }
            }.getOrNull()
        },
    )
}
