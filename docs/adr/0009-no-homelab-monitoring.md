---
status: accepted
---

# The Shell doesn't monitor a homelab

Amends ADR-0003 and ADR-0006. Amended by ADR-0010: there is no Backend, so nothing is kept for older versions of one, and the three colours are called `green`, `red` and `yellow`. The Homelab Section, its Status Strip, the Alerts and the tiles that opened Home Assistant are gone, and with them the Backend's reading of Proxmox, Prometheus, Uptime Kuma and Home Assistant. The Shell is for anyone with an Android TV, and what they want from it is their Apps, their Inputs, what they were watching and a look they like. Watching over servers served one household, took a fifth of the Sidebar and most of the Backend's settings, and tools made for it do it better.

We considered hiding it unless it's configured. We decided against it: every change to the Shell would still have to carry it, for almost nobody.

## Consequences

- The four Sections (Home, Watch, Apps, Settings) are fixed in the TV app. With no WebView left for Home Assistant, the Shell is native throughout.
- A Launch Tile opens an App or an Input. One that opens a Service, in a config file or from a Backend of v0.5 or older, is left out and the others stay. The old settings in `.env`, `homelab.json` and `proxmox-ca.pem` are ignored.
- The Shell and the Backend are updated separately, so each still works with a v0.5 or older version of the other. An older Shell can't read a document whose Colour Roles lack one, and would never be offered an Update, so `unknown` and `critical` are still served, though nothing uses them. `healthy`, `unhealthy` and `warning` keep their names for the same reason: they're the Theme's green, red and yellow, which generated Artwork starts from.
