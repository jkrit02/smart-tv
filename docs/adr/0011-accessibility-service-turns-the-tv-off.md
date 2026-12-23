---
status: accepted
---

# An accessibility service turns the TV off

The Sleep Timer has to turn the TV off while another App or an Input is on screen. Android gives an ordinary App no permission for that. An accessibility service can do it (`GLOBAL_ACTION_LOCK_SCREEN`, which puts the TV to sleep), and the viewer can allow one on the TV itself, in its Accessibility settings, with no computer.

The timer runs inside the service: the TV keeps it running whatever is on screen, so there's no alarm to schedule and no other permission. The service can also draw the last minute's notice over other Apps.

It's kept to that one job. It asks for no events and no screen content, so it can't see what's on screen or typed. It also declares no feedback type, so that Apps drawn with Compose, the Shell among them, don't take it for a screen reader and spend time describing their screens to it (ADR-0004).

## Considered Options

- **A device administrator (`lockNow`).** Rejected: it's a feature Android TVs may leave out, and it asks the viewer for control over the whole device.
- **Pressing Power over ADB, or being signed as part of the firmware.** Rejected: both need a computer, or the vendor.
- **Asking the TV's own sleep timer.** Rejected: Android has no standard one to ask, only each vendor's.

## Consequences

- The viewer has to allow it once. Until then the Sleep Timer's page offers only that. `tv-setup` doesn't do it for them, as it's a strong permission for something not everyone uses.
- Android 13 and later hold this permission back from Apps that didn't come from a store until that's lifted, which on Google TV 14 takes a computer (ADR-0012).
- Turning the TV off by hand, or restarting it, stops the timer, so it can't turn off a TV that's been turned on again.
- Android counts accessibility as on while the service is allowed, which other Apps can see.
