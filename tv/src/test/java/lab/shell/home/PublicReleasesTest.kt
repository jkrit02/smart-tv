package lab.shell.home

import kotlinx.coroutines.runBlocking
import lab.shell.document.ShellRelease
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.ZERO
import kotlin.time.Duration.Companion.hours

/** The releases the TV reads from GitHub. */
class PublicReleasesTest {
    private val github = FakeServer()
    private val path = "GET /repos/jkrit02/smart-tv/releases"

    @After
    fun stop() = github.close()

    private fun release(version: String) =
        """{"tag_name":"v$version","assets":[{"name":"smart-tv-$version.apk","url":"https://api/$version","browser_download_url":"https://github.com/$version.apk","size":5}]}"""

    @Test
    fun `the highest version is the newest, whatever was published last, with its public APK`() = runBlocking {
        github.answers[path] = { 200 to "[${release("0.5.1")},${release("0.10.0")},${release("0.9.0")}]" }
        val releases = PublicReleases(github.url).apply { refresh() }

        assertEquals(ShellRelease("0.10.0", 10_000, "https://github.com/0.10.0.apk"), releases.newest())
    }

    @Test
    fun `while GitHub says not found, there's no release and no fuss`() = runBlocking {
        val releases = PublicReleases(github.url).apply { refresh() }

        assertNull(releases.newest())
    }

    @Test
    fun `GitHub is asked once in a while, not each time`() = runBlocking {
        PublicReleases(github.url, interval = 1.hours).apply { repeat(3) { refresh() } }

        assertEquals(1, github.requests.size)
    }

    @Test
    fun `when GitHub stops answering, the last release stays`() = runBlocking {
        github.answers[path] = { 200 to "[${release("0.5.1")}]" }
        val releases = PublicReleases(github.url, interval = ZERO).apply { refresh() }
        github.answers[path] = { 500 to "" }
        releases.refresh()

        assertEquals("0.5.1", releases.newest()?.version)
    }
}
