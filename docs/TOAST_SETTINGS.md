# Music Toast settings — approved scope

Location: Options → Music & Sounds → Music Toast. The existing Show Music Toast toggle remains the vanilla preference.

## Phase 5C — position and size

- Position: Top left (default), Top right, Bottom left, Bottom right. Apply to the enhanced pause-menu panel only; the transient gameplay notification remains vanilla. Anchor to the selected corner at GUI scale, preserving collision avoidance. If obstructed, move to the nearest safe position without changing the saved choice. If no safe location for the chosen size fits, fall back to vanilla.
- Size: Large (default, 176×62 GUI px), Medium (150×46), Small (120×30). Large retains the approved header, seek bar, clock labels and three controls. Medium shows only the song title and three controls; Small shows only the title until mouse hover over its stable panel rectangle, then replaces it with the three buttons. On mouse exit the title returns. Small and Medium have no progress/seek hitbox. Long names keep scrolling title behavior. No audio/history logic changes.
- Persist position and size per game directory in `config/musictoastenhanced.properties`. Invalid fields individually fall back to defaults. Apply immediately on changing the native menu buttons. Preserve vanilla visibility and volume settings.
- Both loaders share the implementation. All 12 size/corner combinations, actual hitboxes, restart persistence and tiny screen fallback require in-game testing.

## Phase 5D — adaptive inventory display (initial implementation)

Add a toggle to show the enhanced music toast in inventory screens. Inspect the actual occupied bounds of any inventory/container, including nonstandard and modded layouts; consider visible widgets, slots, overlays and recipe-book expansion. Use the user's preferred corner and preferred size, trying smaller modes Large → Medium → Small (or Medium → Small) if space is insufficient. Determine actual available space rather than assuming a fixed vanilla inventory width. Do not write the effective temporary size back to the saved preference. When space becomes available restore the preferred size; if even Small cannot fit without blocking interaction, hide the enhanced panel. Keep inventory clicks and item dragging intact, with native input and no changes to the pause-menu settings. Test survival/creative inventory, chests and modded containers, resizing and recipe-book changes. Exact integration and defaults to be decided in the implementation phase.

## Phase 5D — RGB accent picker (initial implementation)

Add a color setting in Music Toast that opens a native-style RGB color picker inspired by drawing software, with an interactive color selection area and red/green/blue controls. Apply the chosen accent to the green control outlines, progress fill and textured seek thumb; preserve highlight/shadow relationships and pixel-perfect artwork. Retain the current green as default. Include live preview, persistent selection and a reset-to-default action. Exact picker layout to be defined before implementation. Do not recolor the background or vanilla note icon by default.

Phase 5D adds both settings, with inventory default OFF and accent default #A9DB96. In inventories the actual container geometry, active slots, recipe-book bounds, creative tabs, visible children and effect panels are reserved; prefer a smaller size at the selected corner before relocating. Hide while carrying/dragging items or if no panel fits. Arbitrary custom-drawn third-party overlays that do not expose bounds cannot be detected automatically; InventoryToastExclusions is an optional integration interface. The RGB picker has a saturation/brightness plane, hue and exact RGB sliders, live swatch/progress preview, reset, Done and Cancel. Original default green pixels are preserved exactly. Runtime integration tests pending. Configurable keybindings remain planned.
