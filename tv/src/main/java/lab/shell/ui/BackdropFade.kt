package lab.shell.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntSize

/**
 * The Backdrop's crossfade from one image to the next. Both the full-screen Backdrop and the Sidebar's glass
 * draw from it, so the glass fades with the Backdrop it stands in front of. A null image is plain dark: the
 * Backdrop of an item with no artwork, or of one whose image hasn't loaded yet, in the Theme's [ink].
 *
 * Everything that changes during a fade is read only while drawing, so a fade redraws but never recomposes.
 */
@Stable
internal class BackdropFade(initial: ImageBitmap?, ink: Color, private val fadeMs: Int = FADE_MS) {
    /** The colour a null image is drawn in: the Theme's `ink`. Read only while drawing, so a new Theme only redraws. */
    var ink by mutableStateOf(ink)

    private var under by mutableStateOf(initial)
    private var over by mutableStateOf(initial)
    private val progress = Animatable(1f)

    suspend fun fadeTo(image: ImageBitmap?) {
        val start = fadeStart(under, over, progress.value, image)
        under = start.under
        over = start.over
        progress.snapTo(start.from)
        // Linear at one speed, so a fade that resumes or reverses part-way takes only the rest of its time.
        progress.animateTo(1f, tween((fadeMs * (1f - start.from)).toInt(), easing = LinearEasing))
        // The image faded from is out of sight, so it needn't be kept in memory.
        under = over
    }

    /** The full-screen Backdrop: one opaque image at rest, two while fading, the top one with plain paint alpha. */
    fun drawBackdrop(scope: DrawScope) = with(scope) {
        val f = progress.value
        if (f < 1f) drawFull(under, alpha = 1f)
        drawFull(over, alpha = f)
    }

    private fun DrawScope.drawFull(image: ImageBitmap?, alpha: Float) {
        if (image == null) return drawRect(ink, alpha = alpha)
        // Bilinear is enough: the image is already blurred, so stretching it shows no detail to lose.
        drawImage(image, dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = alpha, filterQuality = FilterQuality.Low)
    }

    /**
     * Fills this draw scope, a rounded rectangle with [corner]s, with the part of the Backdrop under it: the part
     * at [topLeft] of a Backdrop drawn across [rootSize]. One rounded draw per image (no clip layer), mapped with
     * a float transform so it lines up with the Backdrop to the sub-pixel.
     */
    fun drawUnder(scope: DrawScope, topLeft: Offset, rootSize: Size, corner: CornerRadius) = with(scope) {
        val f = progress.value
        if (f < 1f) drawPart(under, topLeft, rootSize, corner, alpha = 1f)
        drawPart(over, topLeft, rootSize, corner, alpha = f)
    }

    private fun DrawScope.drawPart(image: ImageBitmap?, topLeft: Offset, rootSize: Size, corner: CornerRadius, alpha: Float) {
        if (image == null) return drawRoundRect(ink, cornerRadius = corner, alpha = alpha)
        // The Backdrop is stretched over the whole screen, so the image maps to the root, offset by where this sits.
        drawRoundRect(brushFor(image, topLeft, rootSize), cornerRadius = corner, alpha = alpha)
    }

    // The brushes for the two images being drawn, so a fade doesn't build a new shader every frame.
    private val brushes = ArrayDeque<Pair<Placed, ShaderBrush>>(2)

    private data class Placed(val image: ImageBitmap, val topLeft: Offset, val rootSize: Size)

    private fun brushFor(image: ImageBitmap, topLeft: Offset, rootSize: Size): ShaderBrush {
        val placed = Placed(image, topLeft, rootSize)
        brushes.firstOrNull { it.first == placed }?.let { return it.second }
        val brush = imageBrush(image, rootSize.width / image.width, rootSize.height / image.height, -topLeft.x, -topLeft.y)
        if (brushes.size == 2) brushes.removeFirst()
        brushes.addLast(placed to brush)
        return brush
    }

    private companion object {
        const val FADE_MS = 500
    }
}

/** Where a Backdrop fade starts: [under] drawn opaque, [over] on top of it at a progress running [from] there to 1. */
internal data class FadeStart<T>(val under: T, val over: T, val from: Float)

/**
 * How to fade to [next] from a fade showing [over] at [progress] on top of [under]. Only two images are ever
 * drawn (ADR-0004), so when focus moves on mid-fade one of them must go: the one showing less, which keeps
 * the jump to at most half strength. Coming back to either image needs no jump at all.
 */
internal fun <T> fadeStart(under: T, over: T, progress: Float, next: T): FadeStart<T> = when {
    next == over -> FadeStart(under, over, progress)
    next == under -> FadeStart(over, under, 1f - progress)
    progress > 0.5f -> FadeStart(over, next, 0f)
    else -> FadeStart(under, next, 0f)
}

/** A [BackdropFade] that fades to [image] whenever it changes, and draws a null image in [ink]. */
@Composable
internal fun rememberBackdropFade(image: ImageBitmap?, ink: Color): BackdropFade {
    val fade = remember { BackdropFade(image, ink) }
    SideEffect { fade.ink = ink }
    LaunchedEffect(image) { fade.fadeTo(image) }
    return fade
}
