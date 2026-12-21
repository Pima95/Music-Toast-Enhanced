> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Collapsible interactive toast

Title menu remains fixed Small top-left. Inventory and pause panels retain their existing requested/effective sizes and collision-safe anchors. Hover reveals a pixel chevron at the inward-facing side (Small vertically centered, Medium/Large upper corner); it points toward the nearest horizontal edge when open and inward when folded. Tabs retain 10/12/14 GUI pixels for Small/Medium/Large. A 240 ms reversible ease slides the existing background and header inside the collision-free rectangle. Widgets/seek are disabled while moving or folded; the tab itself is clickable. No item gestures are intercepted when overlay is suspended. Manual hide persists through song changes on the same screen; idle auto-fold reopens on next playback, and user can reopen while idle. Screen-local state resets when recreating controls/context. Master/music-volume controls and diagnostic switches still suppress the entire panel. Noninteractive gameplay HUD and vanilla transient notification behavior unchanged. No FFmpeg changes in this commit. Automated geometry/state regression added; actual visual/hover/slot behavior requires in-game verification.

## Hover refinement

After maintainer visual feedback, arrows have a five-GUI-pixel inset from the visible panel edge. Small remains centered vertically; Medium/Large keep upper corner. Resting tabs retain 10/12/14 px and have no arrow until there is sufficient space. Hover animates an extra 12 px over 140 ms, showing the inset chevron; moving over the exposed region sustains hover, moving away retracts. Click opens fully with the existing 240 ms animation without first retracting the peek. The whole visible collapsed tab remains clickable for usability. No layout collision expansion outside the original anchor. New state/geometry tests cover all sizes and corners; visual confirmation remains pending.

Maintainer approved the refined visual behavior in game on 2026-12-15. No further graphical changes in this security follow-up.
