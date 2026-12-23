# Smart TV

A home screen for a TV that replaces the vendor home screen while keeping TV inputs and media apps reachable.

## Language

### The pieces

**TV**:
One Android TV or Google TV device running the Shell, with a name of its own (e.g. "Bedroom") shown in the Sidebar; a home may have several, each set up on its own.
_Avoid_: Device, screen, client, room (as the thing itself)

**Shell**:
The full-screen home experience we build, which the TV shows instead of the vendor home screen.
_Avoid_: Custom OS, launcher, dashboard, interface

**Update**:
A release of the Shell later than the one on the TV, which the Shell finds on GitHub and the viewer installs from Settings.
_Avoid_: Deploy, upgrade, patch

**Stock Firmware**:
The TV's original, vendor-supplied operating system, which the Shell runs on top of.
_Avoid_: Base OS, host OS

**App**:
Something installed on the TV itself (e.g. the Jellyfin app, YouTube).
_Avoid_: Channel, program

**Input**:
A physical video source on the TV, such as the HDMI port the PlayStation is plugged into.
_Avoid_: Source, port, HDMI (as a noun for the destination)

**Media Server**:
The viewer's Jellyfin or Plex, holding their movies and shows, that the TV is connected to. A TV has one at most, and shows what it has for one user.
_Avoid_: Library (as the server), backend, provider

### On screen

**Sidebar**:
The glass panel down the left of the Shell that shows the TV's name (the one given it in Settings, or else "TV") and the time and lists the Sections.
_Avoid_: Menu, nav, drawer

**Section**:
One of the destinations listed in the Sidebar (Home, Watch, Apps, Search, Settings), each filling the Content Pane with its own tiles or detail.
_Avoid_: Tab, page, category, menu item

**Search**:
The Section that finds movies and shows on the viewer's Media Server, and Apps on the TV, by name. Choosing a movie or show opens its page in the Media Server's App.
_Avoid_: Find, browse

**Settings**:
The last Section, where the viewer changes how the Shell itself behaves or looks and what it shows, such as choosing its Theme and Home's Launch Tiles, connecting a Media Server or naming the TV.
_Avoid_: Preferences, options, config

**Sleep Timer**:
Turns the TV off after the time the viewer sets in Settings, whatever App or Input is on screen by then.
_Avoid_: Auto-off, standby timer, alarm

**Content Pane**:
The area to the right of the Sidebar, showing the chosen Section.
_Avoid_: Main area, body, grid

**Backdrop**:
The full-screen, blurred artwork of the focused item, behind the whole Shell.
_Avoid_: Hero, wallpaper, ambient, background

**Screensaver**:
What the Shell shows over itself once nobody has used the remote for a while: art from the viewer's Media Server with the clock, or the clock alone with none. Any key ends it, and does nothing else.
_Avoid_: Ambient mode, daydream, slideshow

**Theme**:
The look the Shell draws with: a palette and its Theme Backgrounds, chosen in Settings. The Shell comes with a few, each a folder in the same layout as an Omarchy theme, and with the built-in `shell`, which it draws with until another is chosen.
_Avoid_: Skin, style, colour scheme, appearance

**Theme Background**:
The image that comes with a Theme, if one does; the Default Artwork is made from it. Always "Theme Background", never "background" alone, which would be confused with the Backdrop.
_Avoid_: Wallpaper, background (alone)

**Colour Role**:
One of the Shell's fixed set of named colours, each used for one purpose (e.g. `text` for titles, `accent` for focus). A Theme gives each its value; the Shell draws only with these.
_Avoid_: Theme colour, palette colour, token

**Artwork**:
A focusable item's two images, made on the TV: the sharp tile image drawn on the item, and its Backdrop.
_Avoid_: Thumbnail, icon

**Default Artwork**:
The Artwork for focusable items that have none of their own, such as the TV's Apps and Placeholders.
_Avoid_: Fallback art, generic art

**Heading**:
The title and Detail of the item in view (the focused tile, or the chosen Section's last focused one), at the top of the Content Pane.
_Avoid_: Header, hero text

**Detail**:
The one line about a focusable item, shown in the Heading while the item is in view.
_Avoid_: Subtitle, caption, description

**Placeholder**:
A tile that stands in for content that isn't there, so its Section still has something to focus; it opens nothing.
_Avoid_: Empty state, dummy tile

**Shelf**:
How Home shows Continue Watching: a row of Spines, one of them open.
_Avoid_: Carousel, row, rail

**Spine**:
A Continue Watching item on the Shelf while it isn't open: a narrow upright strip of its artwork with its title running down it.
_Avoid_: Thumbnail, collapsed tile

**Launch Tile**:
A large, focusable item on the Shell that opens one destination (an App or an Input) full-screen.
_Avoid_: Icon, shortcut, card, button

**Continue Watching**:
The partly watched items on the Media Server and the next episode of each series being watched, most recently watched first; what has been left alone for a few weeks drops out. Choosing one opens its page in the Media Server's App (which has its Resume button: the App can't be told to resume from outside). Home shows the first few, and the Watch Section only those Home has no room for, unless the viewer keeps it off Home in Settings: Watch then starts with all of them.
_Avoid_: Up next, recents

**Library Row**:
One of the Watch Section's lines of Posters, for finding something to watch on the Media Server: the unwatched movies last added, the series with episodes to watch that last had one added, and other unwatched movies, picked anew each day. What's in Continue Watching is in none of them.
_Avoid_: Shelf, carousel, category, recommendations

**Poster**:
A movie or series in a Library Row, drawn upright with its cover. Choosing one opens its page in the Media Server's App.
_Avoid_: Card, cover (as the item)
