package lab.shell.tv

import org.junit.Assert.assertEquals
import org.junit.Test

class AppsToTurnOffTest {
    @Test
    fun `an ordinary App can be turned off, whoever put it on the TV`() {
        assertEquals(listOf(false, false), listOf("com.netflix.ninja", "tv.samba.ssm").map { AppFacts(it).isNeeded() })
    }

    @Test
    fun `an App that the TV works with is needed`() {
        val app = AppFacts("com.example.tvmaker.app")
        assertEquals(List(3) { true }, listOf(app.copy(isPartOfSystem = true), app.copy(runsAsSystem = true), app.copy(hasRole = true)).map { it.isNeeded() })
    }

    @Test
    fun `the Play Store, Play Services, the remote, keyboard, web pages and home screens are needed on every TV`() {
        val needed = listOf(
            "com.android.vending", "com.google.android.gms", "com.google.android.tv.remote.service", "com.google.android.inputmethod.latin",
            "com.google.android.webview", "com.google.android.apps.tv.launcherx", "com.google.android.tvlauncher", "com.google.android.tungsten.setupwraith",
        )
        assertEquals(emptyList<String>(), needed.filterNot { AppFacts(it).isNeeded() })
    }
}
