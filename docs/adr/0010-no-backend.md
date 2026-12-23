---
status: accepted
---

# There is no Backend

Supersedes ADR-0002 and ADR-0006's choice to keep an optional Backend, and amends ADR-0003, 0004, 0005, 0007, 0008 and 0009 wherever they speak of one. The Backend was a server program that built a TV's home document, made its Artwork, held its credentials and passed on its Updates. ADR-0006 let a TV do all of that itself ("Standalone"), and once that worked on a real TV the Backend was removed, from the code and from the one home that ran it. Every TV is now what a Standalone one was, so the word is gone too.

The Shell is for anyone with an Android TV, and most of them have no machine that's always on to run a server on. Keeping the Backend for those who do meant two ways to set up a TV, two places for each setting, a data format both sides had to keep reading in each other's older versions, and every feature built and tested twice.

## Considered Options

- **Keep it, as an option.** Rejected for the reasons above. What it did better was for homes with several TVs, and for tinkerers: one place to set them all up, Themes and tile images of one's own, and no Jellyfin token on a TV.
- **Keep only the shared format, so that somebody could write a Backend again.** Rejected: a format that nothing uses isn't kept right.

## Consequences

- Each TV is set up by itself, in its Settings: its Launch Tiles, its Jellyfin, its Theme and its name.
- A TV holds its own Jellyfin token, for the one user who approved it, kept out of Android's backups.
- Themes come with the APK. A new one takes a release.
- A TV finds its Updates in this repository's public releases, with no credential. `tv-setup --release` updates a TV from a computer too.
- There's no Fallback Home: nothing the Shell shows waits on another machine. While Jellyfin can't be reached, the last Continue Watching stays.
- A TV that was set up with a Backend works by itself after the update that removes it. Its Theme and settings stay; its Launch Tiles and Jellyfin are chosen again in Settings.
- The code that makes the home document stays a module of its own (`document/`), apart from Android, as that's what lets it be tested without a TV.
