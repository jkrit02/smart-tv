---
status: accepted
---

# A GPU budget of about two full-screen paints per frame

The Shell targets 60 fps focus animation on the TV, and the TV's GPU (MediaTek M7322, GLES 2.0) only manages about two full-screen paints per 16.7 ms frame. In the home-screen prototype, the Sidebar layout went from 66–77% late frames to 4–7% (median 8 ms) once overdraw was cut to that budget; nothing else came close. So the Shell's drawing follows these rules:

- No live shadows (elevation) and no live blur: shadows are one pre-blurred image, and glass samples pre-blurred artwork.
- No see-through layers that force an offscreen pass: fades modulate alpha directly instead of compositing a layer.
- At most about two full-screen paints per frame, counting the window background, which is switched off because the Backdrop covers it.
- Backdrop artwork is blurred and darkened once, before it's drawn (by the Backend, and since ADR-0010 by the TV itself, off the main thread), so the Backdrop is one opaque draw.

## Consequences

- Visual ideas that layer full-screen effects (gradients over the Backdrop, vignettes, live blur) are ruled out, however good they look in a mock-up.
- The first launch after an APK install stutters while the GPU compiles its shaders; this is a one-off and is not counted against the budget.
