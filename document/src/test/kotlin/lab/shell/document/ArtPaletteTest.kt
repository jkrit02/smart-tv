package lab.shell.document

import org.junit.Test
import java.awt.Color
import kotlin.test.assertEquals

class ArtPaletteTest {
    @Test
    fun `a hue is the very colour the JDK makes of it`() {
        for (i in 0..1000) {
            val hue = i / 997f
            assertEquals(Color.getHSBColor(hue, 0.65f, 0.75f).rgb and 0xFFFFFF, hsb(hue, 0.65f, 0.75f), "hue $hue")
            assertEquals(Color.getHSBColor(hue, 0.8f, 0.3f).rgb and 0xFFFFFF, hsb(hue, 0.8f, 0.3f), "hue $hue")
        }
    }
}
