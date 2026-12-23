import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseKeyTest {
    private val ci = mapOf(
        "RELEASE_KEYSTORE_FILE" to "/tmp/release.p12",
        "RELEASE_KEYSTORE_PASSWORD" to "store-secret",
        "RELEASE_KEY_ALIAS" to "release",
        "RELEASE_KEY_PASSWORD" to "key-secret",
    )

    @Test fun `with the key given, the release build is signed with it`() {
        assertEquals(
            ReleaseKey(storeFile = "/tmp/release.p12", storePassword = "store-secret", alias = "release", keyPassword = "key-secret"),
            ReleaseKey.from(ci::get),
        )
    }

    @Test fun `with no key given, as on this machine, there's no release key and the debug key signs`() {
        assertNull(ReleaseKey.from { null })
    }

    @Test fun `secrets a fork doesn't have arrive empty, and count as not given`() {
        assertNull(ReleaseKey.from { "" })
    }

    @Test fun `half a key is refused, naming what's missing, rather than signing with the debug key`() {
        val refused = assertThrows(IllegalStateException::class.java) {
            ReleaseKey.from((ci - "RELEASE_KEY_ALIAS" + ("RELEASE_KEY_PASSWORD" to ""))::get)
        }
        assertTrue(refused.message, refused.message!!.contains("RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD"))
    }

    @Test fun `half a key is refused naming the four Actions secrets to set, not only what the workflow decodes them to`() {
        val refused = assertThrows(IllegalStateException::class.java) {
            ReleaseKey.from((ci - "RELEASE_KEYSTORE_FILE")::get)
        }
        for (secret in listOf("RELEASE_KEYSTORE_BASE64", "RELEASE_KEYSTORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")) {
            assertTrue(refused.message, refused.message!!.contains(secret))
        }
    }
}
