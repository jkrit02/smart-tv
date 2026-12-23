package lab.shell.document

import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage

/** Artwork drawn with the JDK's imaging, as Android's isn't there in these tests. */
internal object AwtImaging : Imaging<BufferedImage> {
    override fun cover(image: BufferedImage, width: Int, height: Int, ink: Int): BufferedImage {
        val crop = CentreCrop(image.width, image.height, width, height)
        val part = image.getSubimage(crop.left, crop.top, crop.width, crop.height)
        return BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).also { out ->
            out.createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                color = Color(ink)
                fillRect(0, 0, width, height)
                drawImage(part, 0, 0, width, height, null)
                dispose()
            }
        }
    }

    override fun gradient(width: Int, height: Int, from: Int, to: Int) =
        BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).also { image ->
            image.createGraphics().apply {
                paint = GradientPaint(0f, 0f, Color(from), width.toFloat(), height.toFloat(), Color(to))
                fillRect(0, 0, width, height)
                dispose()
            }
        }

    override fun withPixels(image: BufferedImage, change: (pixels: IntArray, width: Int, height: Int) -> Unit): BufferedImage {
        val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        change(pixels, image.width, image.height)
        image.setRGB(0, 0, image.width, image.height, pixels, 0, image.width)
        return image
    }
}
