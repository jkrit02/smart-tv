/**
 * The key CI signs a release with, held in Actions secrets rather than on this machine. Given as
 * environment variables by the release workflow; with none of them, as on this machine or in a fork,
 * there's no release key and the release build is signed with the debug key.
 */
data class ReleaseKey(val storeFile: String, val storePassword: String, val alias: String, val keyPassword: String) {
    companion object {
        val NAMES = listOf("RELEASE_KEYSTORE_FILE", "RELEASE_KEYSTORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")

        /** The Actions secrets the workflow gives those from; RELEASE_KEYSTORE_FILE is decoded from RELEASE_KEYSTORE_BASE64. */
        val SECRETS = listOf("RELEASE_KEYSTORE_BASE64", "RELEASE_KEYSTORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")

        /** The release key from [lookup], null if none of it is given; half a key is refused, not signed with the debug key. */
        fun from(lookup: (String) -> String?): ReleaseKey? {
            // An Actions secret a repository doesn't have arrives as an empty string.
            val given = NAMES.associateWith { lookup(it)?.takeIf(String::isNotEmpty) }
            if (given.values.all { it == null }) return null
            val missing = given.filterValues { it == null }.keys
            check(missing.isEmpty()) {
                "Signing with the release key needs ${missing.joinToString()} too: " +
                    "set all four Actions secrets, ${SECRETS.joinToString()}, or none of them"
            }
            val (file, storePassword, alias, keyPassword) = NAMES.map { given.getValue(it)!! }
            return ReleaseKey(file, storePassword, alias, keyPassword)
        }
    }
}
