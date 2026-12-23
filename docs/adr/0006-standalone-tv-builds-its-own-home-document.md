---
status: superseded by ADR-0010
---

# A Standalone TV builds its own home document

Superseded by ADR-0010, which takes the first option below after all: every TV builds its own home document. Amends ADR-0003, and is amended by ADR-0009, which removes the Homelab Section, Status Strip and Alerts everywhere. The Backend is now optional, so the Shell can be used by people who have no home server to run a Backend on. A Standalone TV builds the same home document a Backend would serve, on the TV, from the TV's own Apps and Inputs and an optional Jellyfin. The code that builds the document (resolving Launch Tiles, Continue Watching and Details, resolving Themes and Colour Roles) moves to a module shared by the Backend and the TV app. Making images and making HTTP calls sit behind small interfaces in that module: the Backend implements them with `java.awt`/`ImageIO` and `java.net.http`, and the TV with `android.graphics` and an Android HTTP client.

A TV is Standalone until `tv-setup` gives it a Backend, so someone who only installs the APK has a working Shell.

## Considered Options

- **Move everything onto the TV and drop the Backend.** Rejected. Every TV in a home would poll the Homelab and hold its own copy of every credential, and each TV's content would be set up separately.
- **A separate, smaller Standalone version inside the TV app.** Rejected. There would be two Continue Watching implementations and two Theme resolvers, and their readability checks and fallbacks would drift apart.
- **Keep the Backend required, and make it easier to run anywhere.** Rejected. It still leaves out people with no machine that's always on.

## Consequences

- On a Standalone TV the Shell holds a credential, its Jellyfin token, which ADR-0003 had kept on the Backend. A TV with a Backend still holds none.
- A Standalone TV has no Homelab Section, Status Strip, Alerts or Fallback Home. Its Launch Tiles, Jellyfin connection and Themes (bundled in the APK) are set up in Settings on the TV.
- A Standalone TV makes Artwork on the CPU, once per image, and caches it on disk. It still draws only pre-blurred bitmaps, so ADR-0004's budget holds. Making Artwork costs memory while the Shell is in the foreground, so this needs measuring with `budget-check.sh`.
- A Standalone TV looks for Updates in this repository's public releases, without a credential (ADR-0007).
- Its Jellyfin token is kept out of Android's backups, so it never leaves the TV.
