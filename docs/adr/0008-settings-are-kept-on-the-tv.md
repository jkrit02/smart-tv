---
status: accepted
---

# Settings are kept on the TV, and the name given there wins

Amended by ADR-0010: there is no Backend, so a TV's name comes only from its Settings, and there is no TV id.

What a viewer sets in Settings (the TV's name, the clock, the date, where Continue Watching shows, names for Inputs) is kept on the TV, as the Theme choice is (ADR-0005), so the Backend stays read-only and a TV with no Backend has the same settings.

The TV's name can now come from two places: `tvs/<id>.json` on the Backend, and Settings. The one given in Settings wins, as it's the later and more deliberate choice of whoever is in front of the TV. Left blank, or the same as the Backend's, nothing is kept and the TV follows the Backend's name.

The name is only what's shown. The TV id, by which the Backend finds the TV's file, is given in the TV setup and never derived from the name on the TV. We considered renaming the id with it, and decided against it: the TV would lose its Launch Tiles until someone renamed its file.

## Consequences

- Editing `name` in `tvs/<id>.json` changes nothing on a TV that was named in Settings.
- Each default is how the Shell was before the setting existed, so an update never changes what a TV shows. The one exception is the Screensaver, asked for as something every TV has: it's on, after five minutes, until it's turned off.
- A stored key and its values keep their meaning in every later release, which reads what earlier ones wrote. A value it doesn't know takes its default, and the other settings stay.
- Uninstalling the Shell or clearing its data resets them.
