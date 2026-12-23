package lab.shell.document

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Where the Shell is released. */
const val SHELL_REPOSITORY = "jkrit02/smart-tv"

/** Where GitHub's API lists the releases of [repository]. */
fun releasesPath(repository: String) = "/repos/$repository/releases?per_page=30"

/** The Shell's newest release with an APK in [json], GitHub's answer to [releasesPath], or null if there's none. */
fun newestRelease(json: String): ShellRelease? = GitHubJson.decodeFromString<List<GitHubRelease>>(json)
    .filterNot { it.draft || it.prerelease }
    .mapNotNull { release ->
        val version = ReleasedVersion.of(release.tag) ?: return@mapNotNull null
        val apk = release.assets.firstOrNull { it.name == "smart-tv-${version.name}.apk" } ?: return@mapNotNull null
        ShellRelease(version.name, version.code, apk.downloadUrl)
    }
    // The highest version, not the latest published: a fix to an older version may come out later.
    .maxByOrNull { it.versionCode }

private val GitHubJson = Json { ignoreUnknownKeys = true }

/** A release's version from its tag, numbered as the build numbers the APK's versionCode (`ReleaseVersion` in buildSrc). */
data class ReleasedVersion(val name: String, val code: Int) {
    companion object {
        private val TAG = Regex("""v((\d{1,4})\.(\d{1,3})\.(\d{1,3}))""")

        /** The version of [tag], e.g. `v1.4.2`, or null if it isn't a release's. */
        fun of(tag: String): ReleasedVersion? {
            val (name, major, minor, patch) = TAG.matchEntire(tag)?.destructured ?: return null
            return ReleasedVersion(name, major.toInt() * 1_000_000 + minor.toInt() * 1_000 + patch.toInt())
        }
    }
}

/** One release as GitHub lists it, with only the fields read here. */
@Serializable
private data class GitHubRelease(
    @SerialName("tag_name") val tag: String,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
)

/** A file on a release, and where anybody can download it. */
@Serializable
private data class GitHubAsset(val name: String, @SerialName("browser_download_url") val downloadUrl: String)
