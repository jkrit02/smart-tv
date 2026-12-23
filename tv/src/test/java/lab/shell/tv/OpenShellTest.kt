package lab.shell.tv

import lab.shell.screen.HomeOpens
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenShellTest {
    @Test
    fun `the Shell opens as a home screen only where Android opens it as one for Home, so that there's never a second`() {
        assertEquals(listOf(HomeOpens.ShellAsHome), HomeOpens.entries.filter(::opensAsHome))
    }
}
