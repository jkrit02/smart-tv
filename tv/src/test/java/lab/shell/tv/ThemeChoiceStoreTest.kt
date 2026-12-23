package lab.shell.tv

import lab.shell.document.ThemeName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The Theme the viewer chose in Settings, kept on the TV (ADR-0005). */
class ThemeChoiceStoreTest {

    private val prefs = InMemoryPreferences()

    @Test
    fun `until a Theme is chosen there's no choice`() {
        assertNull(ThemeChoiceStore(prefs).load())
    }

    @Test
    fun `a chosen Theme is still chosen after the Shell restarts`() {
        ThemeChoiceStore(prefs).save(ThemeName("catppuccin-latte"))

        assertEquals(ThemeName("catppuccin-latte"), ThemeChoiceStore(prefs).load())
    }

    @Test
    fun `choosing another Theme replaces the earlier choice`() {
        val store = ThemeChoiceStore(prefs)
        store.save(ThemeName("catppuccin-latte"))
        store.save(ThemeName("shell"))

        assertEquals(ThemeName("shell"), ThemeChoiceStore(prefs).load())
    }
}
