package lab.shell.tv

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.LinearLayout
import android.widget.TextView
import lab.shell.R
import lab.shell.document.ColourRoles

/**
 * Says over whatever is on screen that the TV is about to turn off. It has the remote while it's there: OK keeps the TV on, and
 * Back hides it, leaving the timer to run out. What's playing goes on under it.
 *
 * It's in the built-in Theme's colours, as it's drawn without the Shell's home document, and with Views, as Compose needs an
 * Activity's plumbing.
 */
class SleepNotice(private val service: AccessibilityService, private val onKeepOn: () -> Unit) {
    private val windows get() = service.getSystemService(WindowManager::class.java)
    private var shown: LinearLayout? = null
    private var title: TextView? = null
    /** Hidden by the viewer, until the next time. */
    private var dismissed = false

    /** Shows that [seconds] are left. */
    fun show(seconds: Int) {
        if (dismissed) return
        if (shown == null) add()
        title?.text = "Turning off in $seconds s"
    }

    /** Takes it away, and lets it be shown again for another timer. */
    fun hide() {
        remove()
        dismissed = false
    }

    private fun remove() {
        shown?.let { windows.removeView(it) }
        shown = null
        title = null
    }

    private fun add() {
        val roles = ColourRoles.Shell
        val panel = object : LinearLayout(service) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                val act = when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> onKeepOn
                    KeyEvent.KEYCODE_BACK -> ({ remove(); dismissed = true })
                    else -> return super.dispatchKeyEvent(event)
                }
                // On the way up, so the App underneath doesn't get half of a press; and only of one that began here.
                if (event.action == KeyEvent.ACTION_DOWN) pressed = event.keyCode
                else if (event.action == KeyEvent.ACTION_UP && pressed == event.keyCode && !event.isCanceled) act()
                return true
            }
            private var pressed = 0
        }
        panel.orientation = LinearLayout.VERTICAL
        panel.isFocusableInTouchMode = true
        panel.background = GradientDrawable().apply { setColor(Color.parseColor(roles.ink)); cornerRadius = dp(16).toFloat(); setStroke(dp(1), Color.parseColor(roles.textDim)) }
        panel.setPadding(dp(24), dp(16), dp(24), dp(18))
        val face = service.resources.getFont(R.font.sofia_sans)
        fun line(text: String, size: Float, colour: String, weight: Int) = TextView(service).also {
            it.text = text
            it.textSize = size
            it.typeface = face
            it.fontVariationSettings = "'wght' $weight"
            it.fontFeatureSettings = "tnum"
            it.setTextColor(Color.parseColor(colour))
            panel.addView(it)
        }
        title = line("", 24f, roles.text, 700)
        line("OK keeps the TV on. Back hides this.", 16f, roles.textDim, 500)
        val params = LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.END; x = dp(40); y = dp(32) }
        try {
            windows.addView(panel, params)
        } catch (e: WindowManager.BadTokenException) {
            // The timer goes on without it.
            Log.w("Shell", "Couldn't say the TV is about to turn off", e)
            return
        }
        shown = panel
        panel.requestFocus()
    }

    private fun dp(value: Int) = (value * service.resources.displayMetrics.density).toInt()
}
