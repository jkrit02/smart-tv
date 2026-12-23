package lab.shell.tv

import android.content.Context
import android.content.SharedPreferences
import lab.shell.document.ThemeName

/**
 * Keeps the Theme the viewer chose in Settings on the TV, by its name, so it survives the Shell restarting (ADR-0005).
 * It's kept even while there's no such Theme, so it comes back if a later Shell has it.
 */
class ThemeChoiceStore(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("theme", Context.MODE_PRIVATE))

    /** The chosen Theme's name, or null until one is chosen. */
    fun load(): ThemeName? = prefs.getString(CHOSEN, null)?.let(::ThemeName)

    fun save(theme: ThemeName) {
        prefs.edit().putString(CHOSEN, theme.value).apply()
    }

    private companion object {
        const val CHOSEN = "chosen"
    }
}
