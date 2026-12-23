package lab.shell.screen

import org.junit.Assert.assertEquals
import org.junit.Test

/** Settings' page for what the Home button opens. */
class HomeButtonTest {
    private val tvHome = TvHomeScreen("com.example.home", turnedOff = false)

    private fun does(homeButton: HomeButton): List<Opening?> = screenState(
        HomeState(), emptyList(), viewerAfter(focus(Section.Settings), ViewerAction.OpenPage(SettingsPage.HomeButton)),
        homeSettings = HomeSettings(homeButton = homeButton),
    ).contentPane.map { it.opens }

    private fun actions(vararg actions: HomeButtonAction) = actions.map(Opening::HomeButton)

    @Test
    fun `it can be made to open the Shell, and given back`() {
        assertEquals(actions(HomeButtonAction.TurnOn, HomeButtonAction.OpenTvHome), does(HomeButton(HomeOpens.TvHome, tvHome)))
        assertEquals(actions(HomeButtonAction.TurnOff, HomeButtonAction.OpenTvHome), does(HomeButton(HomeOpens.ShellByService, tvHome)))
    }

    @Test
    fun `a TV that may refuse it is still asked`() {
        assertEquals(actions(HomeButtonAction.TurnOn, HomeButtonAction.OpenTvHome), does(HomeButton(HomeOpens.TvHome, tvHome, mayBeRefused = true)))
    }

    @Test
    fun `a TV's own home screen that was turned off can be brought back`() {
        assertEquals(actions(HomeButtonAction.RestoreTvHome), does(HomeButton(HomeOpens.ShellAsHome, tvHome.copy(turnedOff = true))))
    }

    @Test
    fun `the page always has something on it`() {
        assertEquals(listOf(null), does(HomeButton(HomeOpens.ShellAsHome, tvHome = null)))
    }
}
