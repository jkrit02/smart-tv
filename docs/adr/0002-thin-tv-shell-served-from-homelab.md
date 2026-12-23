---
status: superseded by ADR-0003
---

# Thin TV: Shell UI served from the homelab

The Shell's UI and its status/alert logic are hosted in the homelab and rendered by a minimal on-TV component; the TV holds no homelab credentials. This lets us iterate without reinstalling anything on the TV and keeps polling close to the Services. The cost is a dependency on the homelab being up, which the Fallback Home covers by always keeping Jellyfin and the PlayStation Input reachable.
