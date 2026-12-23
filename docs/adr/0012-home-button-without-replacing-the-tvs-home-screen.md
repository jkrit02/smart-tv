---
status: accepted
---

# The Home button opens the Shell without replacing the TV's home screen

Until now the Shell was opened by Home only after `tv-setup`, from a computer, turned off the TV's own home screen, which on most TVs outranks any other. That's beyond most people, and it has a cost: uninstall the Shell, or have it break, and the TV has no home screen until the original is enabled again.

So the Shell has an accessibility service, which the viewer turns on in the TV's settings. It takes the Home button and opens the Shell with it, and opens the Shell over the TV's own home screen when that comes up by itself, as after turning the TV on. Nothing on the TV is changed or turned off. Turn the service off, or uninstall the Shell, and Home is the TV's again.

`tv-setup` now turns on the same service. Turning off the TV's own home screen, so that it never flashes by, takes its `--replace-home`. TVs set up that way before stay as they are.

## Considered Options

- **Asking Android to make the Shell the home app.** There's no such setting on most TVs, and their own home screens outrank the choice.
- **The Shell turning off the TV's own home screen itself, over the TV's network debugging.** It can be done without a computer, but it means Developer options, not every TV has network debugging, and it carries the same risk of leaving a TV with no home screen, for people least able to fix that.
- **Only watching for the TV's own home screen, and not taking the button.** Android holds an App back for some seconds after Home is pressed, so every press would show the wrong home screen first.

## Consequences

- An accessibility service can be told a lot, so this one asks for little: which screen comes up, and the remote's buttons. It can't read the screen, and looks only for Home.
- Holding Home always opens the TV's own home screen. If the TV brings that up again and again by itself, the Shell stops opening over it.
- The service runs in a process of its own, so holding Home works even while the Shell hangs, and a crash of the Shell doesn't take the button with it (Android gives up on a crashed service until the TV restarts).
- After three starts in a row that crash or hang, the Shell shows a plain rescue screen in place of itself, with the TV's own home screen and settings on it, and the service leaves Home to the TV. An update, or installing it again, starts afresh.
- With `--replace-home`, uninstalling the Shell leaves a black home screen (tried on Android 11) until the TV's own is enabled again, which the Shell's Settings and rescue screen, the TV's app settings and `--undo` all do. So it's never the default, waits until the Shell has been seen to run and keep running, prefers choosing the Shell over turning anything off, and undoes what it did if Home still doesn't open the Shell.
- Like the Sleep Timer's service (ADR-0011), it declares no feedback type, but only from Android 11: older versions send no events to a service without one.
- Android 13 and later refuse the service to an App installed from a file. Google TV 14 has no setting to lift that, so there a computer has to, once. Installed from a store, the Shell wouldn't be refused.
- The Shell runs on Android 8 and later, where it needed Android 11.
