---
status: accepted
---

# The TV updates itself, through the Backend

Amended by ADR-0010: there is no Backend, so every TV fetches from GitHub itself, as the Standalone one below. How it installs an Update is unchanged.

Installing a new Shell took a laptop on the home network with ADB. Instead, the Backend fetches the newest release's signed APK from GitHub and offers it in the home document, and the TV downloads it from the Backend and installs it over itself when the viewer chooses Update now in Settings. The repository is private, so reading its releases takes a credential, and the Backend holds every credential (ADR-0003). The Backend still takes nothing from the TV (ADR-0005).

## Considered Options

- **The TV fetches from GitHub itself.** Rejected while the repository is private: a GitHub token would have to be put on every TV.
- **The APK inside the Backend's image.** It needs no token, but each update of the TV would first need the Backend deployed again, which is the kind of step this removes.
- **Installing without asking.** Android 11, on the TV it was tried on, makes the viewer confirm every install by an App that isn't a system one. Android 12 and later allow it, and the Shell asks for that there, but it still waits for Update now, so that the Shell never restarts while someone is using it.

## Consequences

- The APK crosses the home network over plain HTTP. Android installs it only if it's signed with the same key as the Shell on the TV and isn't older, so nothing else on the network can give the TV another one.
- Only releases update: a build from a laptop is signed with another key, and moving between the two still means uninstalling.
- An App can't run `cmd package compile`, so the APK carries a baseline profile of the whole Shell and Compose, handed to the TV with it to compile by. Measured on a real TV after updating to 0.4.0, it keeps ADR-0004's budget (6.8% late frames, p90 9 ms).
- A Standalone TV (ADR-0006) has no Backend to be offered Updates by, so it fetches from GitHub itself, with no token: that works only once the repository is public.
- The TV stops the Shell to replace it and then shows the App that was open underneath, home screen or not. So the new Shell opens itself, which Android allows from the background only with the "draw over other Apps" permission. `tv-setup` allows it; the Shell draws over nothing.
