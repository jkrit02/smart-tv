# Themes

A Theme changes the Shell's colours and its default artwork. The Shell comes with three: `shell`, its built-in look, `tokyo-night` (dark) and `catppuccin-latte` (light). Pick one in Settings, under **Themes**, on the TV, which remembers it ([ADR-0005](adr/0005-tv-keeps-its-theme-choice.md)).

| `shell` | `catppuccin-latte` |
|---|---|
| ![Home in the shell Theme](screenshots/home-shell.png) | ![Home in Catppuccin Latte](screenshots/home-catppuccin-latte.png) |
| ![Settings in the shell Theme](screenshots/settings-shell.png) | ![Settings in Catppuccin Latte](screenshots/settings-catppuccin-latte.png) |

## Adding one

A Theme is a folder in [`tv/src/main/assets/themes/`](../tv/src/main/assets/themes), in the same layout as [Omarchy](https://github.com/basecamp/omarchy)'s, so an Omarchy theme can be copied in. It's part of the app, so it takes a build or a release to reach a TV. The Shell reads:

- `colors.toml`: the palette, as `key = "#RRGGBB"` lines. Required.
- `backgrounds/`: PNG, JPEG or WebP images. The first by file name becomes the default artwork; with none, it's generated from the colours.

Everything else in the folder is ignored. Add the Theme's colours to `ThemeColoursTest`, which also checks that none of them falls back.

## Colours

The Shell uses eight colours. Each takes the first of these keys that `colors.toml` has:

| Colour | Used for | Keys in `colors.toml` |
|---|---|---|
| `ink` | plain background, text on the focused section | `darker_background`, `background` |
| `text` | titles | `bright_foreground`, `foreground` |
| `textDim` | details and unchosen sections | `dark_foreground`, `muted`, `color7` |
| `accent` | focus | `accent` |
| `glass` | the Sidebar | `lighter_background`, `color0` |
| `green` | generated artwork | `green`, `color2` |
| `red` | generated artwork | `red`, `color1` |
| `yellow` | generated artwork | `yellow`, `color3` |

A missing colour is replaced by the built-in one. So is one that's too hard to read: `text` on `ink` needs a contrast of 4.5:1, and `textDim` on `ink` and `ink` on `accent` need 3:1. A `textDim` under 6:1 on `ink` is lightened towards `text` (darkened, in a light Theme) until it gets there, so it also reads over artwork.
