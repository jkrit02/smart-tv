---
status: accepted
---

# The TV keeps its Theme choice; the Backend stays read-only

Amended by ADR-0010: there is no Backend and no Default Theme, and the TV keeps its choice as before.

A Theme chosen in Settings on the TV is kept on the TV and sent with every fetch of the home document. The Backend serves that Theme if it has it, and otherwise the Default Theme its config names. We considered a write endpoint on the Backend that stores the choice. We decided against it: it would be the TV's first write to the Backend, so it would need rules for who may call it, and for which wins when the config on the Homelab is also edited by hand. Keeping the choice on the TV means the Backend has neither.

## Consequences

- The Backend's Theme config names only the Default Theme. Editing it by hand changes what a TV that has chosen a Theme shows only if that chosen Theme is removed.
- A reinstall, or clearing the TV app's data, forgets the choice and the Shell goes back to the Default Theme.
