package lab.shell.screen

/** What one release changed, in the viewer's words. */
data class ReleaseNotes(val version: String, val changes: List<String>)

private const val VERSION = "## "
private const val CHANGE = "- "

/** The releases in the changelog [text], in its order, newest first: a `## ` line is a version, and each `- ` line under it a change. */
fun releaseNotes(text: String): List<ReleaseNotes> {
    val releases = mutableListOf<ReleaseNotes>()
    for (line in text.lines().map(String::trim)) {
        if (line.startsWith(VERSION)) {
            releases += ReleaseNotes(line.removePrefix(VERSION).trim(), emptyList())
        } else if (line.startsWith(CHANGE) && releases.isNotEmpty()) {
            val last = releases.removeAt(releases.lastIndex)
            releases += last.copy(changes = last.changes + line.removePrefix(CHANGE).trim())
        }
    }
    return releases
}
