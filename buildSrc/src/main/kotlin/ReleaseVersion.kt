/**
 * A release's version, from its tag: `v1.4.2` is versionName `1.4.2` and versionCode 1004002
 * (major, minor and patch with three digits each for minor and patch), so a later release always
 * has a greater versionCode and installs over an earlier one.
 */
data class ReleaseVersion(val name: String, val code: Int) {
    companion object {
        fun of(tag: String): ReleaseVersion {
            val name = tag.removePrefix("v")
            val parts = Regex("""(0|[1-9]\d{0,3})\.(0|[1-9]\d{0,2})\.(0|[1-9]\d{0,2})""").matchEntire(name)?.destructured
            require(parts != null) { "A release is tagged vMAJOR.MINOR.PATCH (minor and patch under 1000), not \"$tag\"" }
            val (major, minor, patch) = parts.toList().map { it.toInt() }
            // Android's versionCode tops out at 2100000000.
            require(major < 2100) { "A release's major version is under 2100, not \"$tag\"" }
            return ReleaseVersion(name, major * 1_000_000 + minor * 1_000 + patch)
        }
    }
}
