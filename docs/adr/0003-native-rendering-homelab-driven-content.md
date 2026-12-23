---
status: accepted
---

# Native rendering on the TV, content driven by the homelab

Supersedes ADR-0002. Amended by ADR-0009: there is no Homelab Section and no Home Assistant screen any more; and by ADR-0010: there is no Backend, and the TV does what it did. The TV (MediaTek M7322, 1.38 GB RAM with ~385 MB free, Android 11) can't afford a WebView-based Shell: it costs 100–150 MB, makes the Shell a likely low-memory kill while Jellyfin plays, and stutters on focus animations. So the Shell renders natively (Jetpack Compose for TV), while the Backend still decides which rows and tiles appear, supplies all data, and holds every credential. Android 11 has no live blur, so frosted-glass surfaces use artwork pre-blurred by the Backend.

## Consequences

- Visual changes need a new APK on the TV (since ADR-0007 the TV can install a release itself); content and layout changes don't.
- The five Sections (Home, Watch, Homelab, Apps, Settings) are fixed in the TV app; the Backend decides only what appears inside them. Fallback Home has to show Sections without the Backend, so the app must know them anyway.
- The one exception is Home Assistant, opened in a WebView created only for that screen and released when the viewer leaves it.
