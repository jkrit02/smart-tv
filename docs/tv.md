# The TV

Installing, setting up and updating the Shell.

## Installing

The [README](../README.md#get-started) has the steps for the TV alone. The APK can also come from a USB stick, with a file manager app.

With a computer, `./tv-setup`, [below](#setting-up-from-a-computer), does both steps.

## The Home button

In Settings on the TV, **Home button** has it open the Shell, with no computer. `./tv-setup` turns on the same thing from a computer. Either way:

- The TV's own home screen stays as it was, underneath. It may show for a moment as the TV starts.
- Holding Home opens it. Pressing Home goes back to the Shell.
- Turn it off in the same place, or uninstall the Shell, and Home is the TV's again.

See [ADR-0012](adr/0012-home-button-without-replacing-the-tvs-home-screen.md) for how and why.

### Home button problems

- **The switch is grey, or goes straight back off.** See [below](#the-switch-wont-stay-on).
- **It turned itself off later.** Some TVs may do that, after a restart for example. Turn it on again.
- **Home still opens the TV's own home screen.** Turn the switch off and on again, or restart the TV.

### The switch won't stay on

Android 13 and later refuse this to an app that was installed from a file, as the Shell is. It protects people from harmful apps, and Google TV 14 has no setting that lifts it. If your TV has one, it's in the TV's Settings, under **Apps**, then **Shell**: **Allow restricted settings**. Otherwise a computer on the same network can lift it, for the Shell only:

1. On the TV, open **Settings**, then **System**, then **About**, and press OK on **Android TV OS build** seven times. Go back to **System**, open **Developer options**, and turn on **USB debugging** (or **Network debugging**).
2. Find the TV's IP address in its **Network & Internet** settings.
3. On the computer, download [Android's platform tools](https://developer.android.com/tools/releases/platform-tools), unzip them, and open a terminal in that folder.
4. Type these, with your TV's address, and choose **Allow** when the TV asks. On a Mac or Linux, type `./adb` in place of `adb`; in Windows PowerShell, `.\adb`.
   ```
   adb connect <tv-ip>
   adb shell appops set lab.shell ACCESS_RESTRICTED_SETTINGS allow
   ```
5. On the TV, turn the switch on again. Then turn debugging back off.

Uninstalling the Shell undoes this. `./tv-setup <tv-ip>` does steps 4 and 5 for you, if you have this repository.

### Getting the TV's own home screen back

Turn off **Home opens this app** in Settings, under **Home button**, or uninstall the Shell.

A TV set up with `tv-setup` before version 0.10, or with `--replace-home`, has its own home screen turned off, and any of these turns it on:

- In the Shell's Settings, under **Home button**, choose **TV's own home screen**, then **Enable**.
- From a computer: `./tv-setup <tv-ip> --undo`.
- In the TV's own Settings, under **Apps**, find **Android TV Home** or **Google TV Home** and choose **Enable**.

Do that before uninstalling the Shell: with neither home screen, Home shows a black screen. The TV isn't broken. Its settings still open from the remote's settings button, if it has one, or by asking the Assistant, and the last two ways above still work. A factory reset, from the TV's settings or its recovery menu, always gives back the TV as it was sold, as the Shell never changes its system software.

## Setting up from a computer

This is done over ADB, so turn on network debugging on the TV and keep it awake.

```
./tv-setup <tv-ip>
```

This installs the latest [release](releases.md) if the TV doesn't have the Shell yet, compiles it, lets it install its own updates, and has the Home button open it. Running it again doesn't reinstall. It leaves the Home button alone until it has seen the Shell run and keep running.

| Option | What it does |
|---|---|
| `--mac <mac>` | Finds the TV by its MAC address, in place of its IP. It searches the computer's own network, or `--subnet <a.b.c>` |
| `--release`, `--apk <file>`, `--build` | Installs the latest release, that file, or a build of this checkout, over the Shell that's there |
| `--replace-home` | Turns the TV's own home screen off, so that it never shows. If Home still doesn't open the Shell, it's turned on again. Read [getting it back](#getting-the-tvs-own-home-screen-back) first |
| `--undo` | Gives Home back to the TV's own home screen. The Shell stays installed |

`./tv-setup --help` lists everything, and `./test/tv-setup/run.sh` tests the script without a TV.

## Settings

Settings on the TV has these. The ones with an arrow open a page of their own; Back leaves it.

| Setting | What it does |
|---|---|
| Themes | Chooses the colours and background. See [Themes](themes.md) |
| Home button | What it opens: the Shell, or the TV's own home screen. See [The Home button](#the-home-button) |
| Clock | 24-hour or 12-hour |
| Date | On shows it under the time |
| Screensaver | After 2, 5 or 10 minutes without the remote, or off. It shows artwork from your Jellyfin or Plex with the clock, or only the clock with neither connected. It's only over the Shell itself, not over other apps, and after an hour the TV sleeps as it always would |
| Home tiles | Chooses the apps and inputs on Home. OK adds one after the others or takes it off, so to reorder them, take them off and add them in order. Until you choose, Home has every input and the first few apps |
| HDMI names | Names an HDMI port or other input after what's plugged in, such as "PlayStation", up to 20 characters. Blank goes back to the TV's own name for it. The name shows in this app only |
| Continue Watching | On Home, or in Watch |
| Jellyfin or Plex | Connects one server, either kind. See [below](#jellyfin-or-plex) |
| Sleep timer | Turns the TV off in 15 minutes to 2 hours, whatever is on by then. See [below](#sleep-timer) |
| TV name | Any name up to 20 characters. Blank goes back to "TV" |

**What's new** shows what each release changed, from [the changelog](../tv/src/main/assets/CHANGELOG.md).

All of these stay through updates. Uninstalling the Shell or clearing its data resets them. An app or input that's gone leaves its place on Home, and is back there if it returns. See [ADR-0008](adr/0008-settings-are-kept-on-the-tv.md).

### Jellyfin or Plex

The TV can be connected to one server, for Continue Watching, Watch, Search and the screensaver. Choosing a movie or show opens it in the server's own app, so install that too. The TV keeps the token the server gives it until you disconnect.

- **Jellyfin**: choose a server found on your network, or type its address. The TV shows a code: in Jellyfin on your phone or computer, open your profile, then Quick Connect, and enter it.
- **Plex**: choose **Sign in**. The TV shows a code: go to [plex.tv/link](https://plex.tv/link) on your phone or computer and enter it. If you can use several servers, choose one.

Plex support is new. It has been tried with a stand-in server, but not yet with a real one or with the Plex app. If something doesn't work, please [report it](https://github.com/jkrit02/smart-tv/issues), with your Plex app's version if a title doesn't open.

For Plex:

- Continue Watching is Plex's own, so how long a title stays there is set on the server, under **Library**.
- Watch leaves out libraries that are kept off Plex's home screen.
- In the Plex app from version 2026.19, an episode opens its show's page, not its own.
- If the server moves to another address, disconnect and sign in again.

See [ADR-0013](adr/0013-jellyfin-or-plex.md) for the design.

### Sleep timer

The first time, the timer asks to be allowed: OK opens the TV's settings. Find **Accessibility** there (on most TVs under **Device Preferences** or **System**), and turn on **Shell sleep timer**. No computer is needed. Android then warns that the service can collect what you type: it says so of every service like this, but this one asks for none of that and only turns the TV off. Android 13 and later may turn the switch back off: see [The switch won't stay on](#the-switch-wont-stay-on).

While it's set, the Sidebar says how long is left. For the last minute a notice counts down over whatever is on: OK keeps the TV on, and Back hides the notice. Turning the TV off by hand stops the timer.

See [ADR-0011](adr/0011-accessibility-service-turns-the-tv-off.md).

## Apps

Apps lists every app on the TV. **Show or hide apps**, after them, hides the ones you don't use and brings them back. An app you install later is shown. Hiding one only takes it out of Apps: it stays installed, and on Home if it's there. This stays through updates too.

### Turning apps off

**Turn off apps**, the last button, is for the apps that came with the TV and you don't want. It works on the TV alone:

1. Choose an app. The TV's own page about it opens.
2. Choose **Disable**, or **Uninstall** if the TV offers that, and confirm.
3. Press Back until you're in Shell again. The app now says **Turned off**.

An app that's off stays on the TV but can't run, and is gone from Apps. **To bring it back**, choose it in the same list, then **Enable**. An app you uninstalled comes back from the Play Store, if it's there.

The list leaves out what the TV may need, such as its home screen, settings, inputs, keyboard and the Play Store. If you don't know what an app is, leave it on. Some TVs don't let certain apps be turned off, and then their page has no **Disable**.

Some TVs also track what you watch, with no app to turn off. Look for that under **Privacy** in the TV's settings.

See [ADR-0014](adr/0014-the-tvs-own-page-turns-apps-off.md) for how and why.

## Updating

The TV looks for a new [release](releases.md) on this repository's GitHub page every 6 hours while it's used. When there is one, Settings gets a dot in the Sidebar and an **Update now** button. The update keeps the TV's settings and theme. Android 11 asks to confirm each one; later versions may not. The Shell then opens again by itself; if it doesn't, press Home.

There's nothing to turn on. The first time, Android asks you to allow the Shell to install apps, unless `tv-setup` already did. To update it from a computer instead, use `./tv-setup <tv-ip> --release`.

See [ADR-0007](adr/0007-tv-updates-itself-through-the-backend.md) and [ADR-0010](adr/0010-no-backend.md) for the design.

## Installing a local build

`./tv-setup <tv-ip> --build` builds the Shell from this checkout and installs it.

A local build is signed with a debug key, so it can't replace a released version, or the other way round. `tv-setup` then offers to uninstall the Shell first, which forgets the TV's settings, its Jellyfin or Plex and its theme.

## Performance check

`./budget-check.sh <tv-ip> [--runs N] [--warm-up]` measures the installed Shell on the real TV, in about two minutes. It takes `--mac` as `tv-setup` does. The limits, from [ADR-0004](adr/0004-gpu-budget-two-full-screen-paints.md), are 10% late frames, p50 under 10 ms, p90 under 16.7 ms and 120 MB of memory.

| Exit status | Meaning |
|---|---|
| 0 | Within budget |
| 1 | Over budget |
| 2 | TV not found, asleep, or the Shell isn't installed |
| 3 | Too few frames measured; focus probably didn't move |

`./budget-check.sh evaluate RUN_DIR...` judges saved runs again, and `./test/budget-check/run.sh` tests the script without a TV.
