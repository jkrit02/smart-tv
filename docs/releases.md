# Releases

A release publishes the Shell, as `smart-tv-<version>.apk` on [GitHub Releases](https://github.com/jkrit02/smart-tv/releases). The same file is there as `smart-tv.apk`, so that the README can give one address for the latest.

## Publishing one

First add the version to [the changelog](../tv/src/main/assets/CHANGELOG.md), in words for whoever watches the TV. It becomes the release's notes, and the TV shows it in Settings under **What's new**. A version that isn't in it isn't released.

In GitHub, open **Actions → Release → Run workflow**, stay on `main`, and enter the version, such as `1.4.2`. This works from the mobile app too. Pushing a tag does the same: `git tag v1.4.2 && git push origin v1.4.2`.

The workflow runs the tests first. If it fails partway, run it again with the same version and commit.

Versions are `MAJOR.MINOR.PATCH`, with major under 2100 and the others under 1000. Always go up, because Android won't install an older version over a newer one.

TVs then offer the new Shell [by themselves](tv.md#updating).

## The signing key

The key is in the repository's Actions secrets: `RELEASE_KEYSTORE_BASE64` (a PKCS12 keystore), `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`.

With none of them, as in a fork, the workflow tests and builds but doesn't publish. Local builds are signed with the debug key; to use the release key, set `RELEASE_KEYSTORE_FILE` and the last three as environment variables. A build with only some of them set fails.

`./gradlew -p buildSrc test` tests how a build reads its version and key.
