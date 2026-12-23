package lab.shell.ui

import android.graphics.Matrix
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush

/**
 * A brush that paints [image] scaled by [scaleX]×[scaleY] and then moved by [dx],[dy], in float precision.
 * Filling a rounded shape with it draws a rounded image in one draw, without a clip layer (ADR-0004).
 */
internal fun imageBrush(image: ImageBitmap, scaleX: Float, scaleY: Float, dx: Float, dy: Float): ShaderBrush =
    object : ShaderBrush() {
        override fun createShader(size: Size): Shader = ImageShader(image).apply {
            setLocalMatrix(Matrix().apply { setScale(scaleX, scaleY); postTranslate(dx, dy) })
        }
    }

/** A brush that centre-crops [image] to fill a [box] drawn from its top left, as ContentScale.Crop would. */
internal fun coverBrush(image: ImageBitmap, box: Size): ShaderBrush {
    // Scaled to cover the box, centred; its overflow lies outside the shape drawn, so it's never seen.
    val scale = maxOf(box.width / image.width, box.height / image.height)
    return imageBrush(image, scale, scale, (box.width - image.width * scale) / 2, (box.height - image.height * scale) / 2)
}
