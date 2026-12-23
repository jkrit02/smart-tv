---
status: accepted
---

# Unwanted Apps are turned off on the TV's own page for each

TVs come with Apps that nobody asked for, and hiding one in the Apps Section leaves it able to run. The Shell can't turn another App off itself: Android keeps that for the system and for a computer over ADB.

So the Apps Section has a page, **Turn off apps**, that lists the Apps the TV can do without. Choosing one opens the TV's own page about it, where the viewer presses Disable, Enable or Uninstall. The list then says which are off. Nothing is chosen for the viewer, no computer is needed, and the TV itself has the last word: Android's TV settings don't offer Disable for the home screen, or for an App signed as the system is.

## Considered Options

- **`tv-setup` turning off a list of packages.** It reaches more, trackers without an icon among them. But ADB turns off what the TV's own settings protect. People have reported TVs that restart over and over, or lose their Wi-Fi, HDMI or remote, and which packages do that differs by TV maker, so a list would never be finished.
- **The Shell using ADB on the TV itself.** The same risk, for people least able to undo it.

## Consequences

- The list leaves out what the TV may need, more than the TV's settings do: home screens, settings, keyboards, whatever shows Inputs and channels, anything signed or running as the system, the Play Store, Play Services, web pages, the remote and voice. See `AppsToTurnOff.kt`. When in doubt it leaves an App out, as the viewer can still find it in the TV's settings.
- It lists only Apps that have an icon to open them with. A tracker with none isn't there; many TVs have a privacy setting that stops it.
- An App that's off stays installed, and its place in this list is where it's turned on again. One that didn't come with the TV can be removed, and then comes back only by installing it.
- A TV maker can change its settings, so a TV may offer no Disable for an App on the list.
- A factory reset turns everything on again.
