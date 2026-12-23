package lab.shell.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import lab.shell.document.JellyfinSettings
import lab.shell.document.LibraryArt

/** One movie's or series' art, ready for the Screensaver to draw across the whole screen. */
class ScreensaverPicture(val title: String, val image: ImageBitmap)

/** The Screensaver's pictures from [connection]'s library. */
internal class ScreensaverArt(connection: JellyfinConnection) {
    private val settings = JellyfinSettings(connection.url, token = connection.token, userId = connection.userId)
    private val library = LibraryArt(settings, AndroidHttpGet(settings.url, settings.timeout)) { Log.w("Shell", it) }

    // One thread at a time, as LibraryArt needs, even if an earlier call was given up on.
    private val oneAtATime = Dispatchers.IO.limitedParallelism(1)

    /** The next picture, or null if there's none to be had now. */
    suspend fun next(): ScreensaverPicture? = withContext(oneAtATime) {
        val picture = library.next() ?: return@withContext null
        val source = BitmapFactory.decodeByteArray(picture.bytes, 0, picture.bytes.size) ?: return@withContext null
        val image = AndroidImaging.cover(source, WIDTH, HEIGHT, ink = 0)
        source.recycle()
        dim(image)
        // Kept only by the GPU, as each takes 8 MB.
        val drawn = image.copy(Bitmap.Config.HARDWARE, false)?.also { image.recycle() } ?: image
        ScreensaverPicture(picture.title, drawn.asImageBitmap())
    }

    companion object {
        private const val WIDTH = 1920
        private const val HEIGHT = 1080

        /** Darkens [image] a little, and its foot a lot, so the white clock reads on any of them. Done once here, not while drawing (ADR-0004). */
        internal fun dim(image: Bitmap) {
            val height = image.height.toFloat()
            val paint = Paint(Paint.DITHER_FLAG)
            paint.shader = LinearGradient(
                0f, 0f, 0f, height, intArrayOf(0x33000000, 0x33000000, 0xC0000000.toInt()), floatArrayOf(0f, 0.45f, 0.85f), Shader.TileMode.CLAMP,
            )
            Canvas(image).drawPaint(paint)
        }
    }
}
