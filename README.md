# Smart TV

A home screen for Android TV that replaces the vendor's. It puts what you're watching, your apps and your TV inputs one press away.

![The Shell's Home Section](docs/screenshots/home-shell.png)

*Drawn by the app with made-up content.*

## What it does

- **Home**: the first few Continue Watching items, and tiles that open an app or a TV input.
- **Watch**: something new from your Jellyfin or Plex: the latest movies and shows, and movies you haven't seen.
- **Apps**: every app on the TV. Hide the ones you don't use, or [turn off](docs/tv.md#turning-apps-off) the ones that came with the TV and you don't want.
- **Search**: finds a movie or show in your Jellyfin or Plex, or an app on the TV, by name.
- **Settings**: name the TV, choose a theme and a 12 or 24-hour clock, and more; or update the app with **Update now**. See [Settings](docs/tv.md#settings).

It needs nothing but the TV. If you have a [Jellyfin](https://jellyfin.org) or [Plex](https://www.plex.tv) server, connect it in Settings to get Continue Watching and to search your movies and shows.

## Get started

You need a TV, or a box or stick plugged into one, that runs **Android TV or Google TV**, with Android 8 or later. Samsung, LG, Roku and Fire TV can't run it.

You don't need a computer, except perhaps on the newest TVs (Android 13 or later). There, the Home button in step 2 and the sleep timer may need one, once.

The app is called **Shell** on the TV.

**1. Install it**

1. On the TV, open the **Play Store**, and install **Downloader** (by AFTVnews).
2. Open Downloader and type this address, then choose **Go**:
   `github.com/jkrit02/smart-tv/releases/latest/download/smart-tv.apk`
3. The TV says it can't install apps from Downloader yet. Choose **Settings**, turn **Downloader** on, and press Back.
4. Choose **Install**, then **Open**.

**2. Make the Home button open it**

1. In Shell, go to **Settings**, then **Home button**, and press OK on **Home opens this app**.
2. The TV's accessibility settings open. Choose **Shell Home button**, near the end of the list, turn it on, and choose **OK**.
   - On older TVs the TV's main settings open instead. Find **Accessibility**, which is often in **Device Preferences** or **System**, then choose **Shell Home button**.
   - The TV warns that Shell could collect the text you type. Android says that about any app that may use a remote button. Shell looks only for the Home button, and saves and sends nothing.
3. Shell opens again by itself. Press Home from any app to come back to it.

If the switch goes back off by itself, your TV wants a computer to allow it: see [The switch won't stay on](docs/tv.md#the-switch-wont-stay-on). Until then, open Shell like any other app.

**3. Make it yours**

In **Settings**, choose the apps and inputs on Home, a theme, and your Jellyfin or Plex if you have one.

### Is it safe for my TV?

Yes. It's an ordinary app: it doesn't change the TV's software, and your TV's own home screen stays where it was.

- **To see the original home screen**, hold the Home button for a second.
- **To go back to it for good**, open **Settings**, then **Home button**, and press OK on **Home opens this app**. Or uninstall Shell like any app.
- **If Shell ever breaks**, the Home button goes back to the original home screen by itself.

## How it works

| Part | What it is |
|---|---|
| `tv/` | The **Shell**, the Android TV app (Android 8 or later). |
| `document/` | What the home screen is made of, such as Continue Watching, themes and artwork, apart from Android so that it's tested on a computer. |

Everything runs and is kept on the TV: there's no server to run and no account to make. The Shell talks only to your Jellyfin or Plex server, if you connect one, to plex.tv while you sign in to Plex, and to GitHub, to look for updates.

## Development

Needs JDK 17 and the Android SDK.

```
./gradlew :document:test :tv:testDebugUnitTest   # tests, no TV needed
./gradlew :tv:assembleRelease                    # the APK
```

`./tv-setup <tv-ip> --build` builds the Shell and installs it on the TV. It can't install over a released version without uninstalling it; see [Installing a local build](docs/tv.md#installing-a-local-build).

## More

- [The TV](docs/tv.md): setup, updates, local builds and the performance check
- [Themes](docs/themes.md): the ones there are, and adding one
- [Releases](docs/releases.md): publish a new version
- [Glossary](GLOSSARY.md) and [decisions](docs/adr/): the project's vocabulary, and why it's built this way

## Licence

[MIT](LICENSE). The bundled Sofia Sans font is under the [SIL Open Font License](tv/licenses/sofia-sans-OFL.txt), and the themes' palettes are from Omarchy, also under MIT.
