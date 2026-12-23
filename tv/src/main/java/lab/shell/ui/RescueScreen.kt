package lab.shell.ui

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * What the Shell shows when it keeps failing to start: [text], and [buttons] by their labels. It's made of Android's own
 * views and nothing of the Shell's, so that whatever broke the Shell doesn't break this too.
 */
fun rescueScreen(activity: Activity, text: String, buttons: List<Pair<String, () -> Unit>>): View =
    LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(Color.BLACK)
        addView(TextView(activity).apply {
            this.text = text
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 48)
        })
        buttons.forEachIndexed { index, (label, onPress) ->
            addView(Button(activity).apply {
                this.text = label
                isAllCaps = false
                isFocusableInTouchMode = true
                setOnClickListener { onPress() }
                if (index == 0) requestFocus()
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
    }
