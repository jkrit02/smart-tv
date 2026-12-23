---
status: accepted
---

# A TV shows one Media Server, a Jellyfin or a Plex

Continue Watching, Watch, Search and the Screensaver came only from a Jellyfin. Many of the people the Shell is for have a Plex instead, so a TV can now be connected to either. Both sit behind one interface in `document/` (`MediaServer`), whose calls are what those four need, so nothing past it knows which kind it is, but for opening an item in the server's own App.

The viewer signs in to Plex with a code entered at plex.tv/link, as in Plex's own TV apps. plex.tv then says which servers they may use and where those are. The Shell finds the best address that answers as that server, keeps it and the user's token for that one server, and from then on talks only to the server.

## Considered Options

- **Both at once, their items mixed.** Rejected for now: few homes run both, and it would mean telling apart the same movie on each, and every setting and failure twice over.
- **Typing a Plex server's address, as for Jellyfin.** Rejected: Plex has no way to sign in at the server itself, so plex.tv is needed anyway, and it knows the address.
- **Keeping the Plex account's token, to look up the server's address again when it changes.** Rejected: that token reaches the whole account, and a server at home seldom moves. The viewer signs in again.
- **Plex's newer signed tokens, which expire after a week.** Rejected while the older ones work: a TV left off for a while would need more code to stay signed in.

## Consequences

- The TV still holds one credential at most, kept out of Android's backups, as before. For the viewer's own server Plex gives a token as strong as the account's.
- No token is sent to an address before the server there has said it's the right one, nor unencrypted outside the home network.
- Continue Watching is Plex's own, in its order; how long it keeps what's been left alone is the server's setting, where for Jellyfin the Shell decides.
- Plex documents no link that opens an item in its App, and version 2026.19 stopped taking the one there was. The Shell picks the link by the App's version. For newer ones only links to movies and shows are known, so an episode opens its show.
