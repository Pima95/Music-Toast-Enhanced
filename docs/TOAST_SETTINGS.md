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

## Phase 5E — color picker refinement and inventory overflow

Rename the visible setting to Controls color (Colore dei controlli); preserve the existing config key and original default #A9DB96. The preview chip uses a 17×17 pixel-art bevel with stepped corners and asymmetric highlights/shadows. Seven preset swatches (red, orange, gold, cyan, blue, purple, pink) plus the existing default reset are available below the preview. The native HEX edit box accepts six digits with optional #, synchronizes RGB/HSV/preview immediately for valid values, preserves cursor during entry, and disables Done for incomplete values. Sliders, plane, presets and reset synchronize the field. Done persists; Cancel/Escape discards. Inventory placement now reserves a two-GUI-pixel safety gutter around actual occupied regions, hides completely when no size fits, and exposes an optional explicit hide method for full-screen modded containers. The pause menu and saved dimensions remain unchanged. Actual modded inventory integration still needs runtime tests.

## Phase 5F — personal palette and music packs UI

Add a persistent ordered personal color palette (up to 64 colors, paginated in the picker). Save adds a valid unique non-preset color immediately; Delete is enabled only for a valid selected personal color and removes only that entry. Default green and all seven presets are immutable and excluded from personal duplicates. Palette actions persist independently of the applied accent; Done applies the current color, Cancel/Escape discards only the unsaved current accent. HEX is populated with the selected accent when opening and uses explicit opaque text colors; synchronize both ways as before. Preserve an unfinished draft across resize. The new Music Packs submenu has a built-in Minecraft pack selected by default, a toggle whose setting is saved with Done, and disabled Add songs/Add folder buttons clearly marked as pending. This increment is GUI-only for music packs: disabling Minecraft does not yet change the actual audio. Do not select storage paths, formats, import mechanisms, playback integration or history filters until the next design phase. No music files are copied or scanned.

## Phase 5G — persistent idle toast, pack selector and frameless palette

Keep the enhanced pause and enabled inventory panels visible between tracks, showing a localized idle title, an inactive seek bar (Large) and available navigation controls. Keep the vanilla visibility, music volume and collision/drag guards; transient notifications are unchanged. Minecraft 1.21.6 already offers Constant frequency, so retain its native frequency cycle. The music pack selector now uses native selection lists in Available/Selected columns, with the Minecraft entry movable between them. Done saves; Cancel/Escape discards. No actual playback filtering, directory scanning, or imports. Preset and personal swatches retain their pixel-art bevel without rectangular gray backings; empty slots are invisible and selection/focus uses a small underline. Runtime tests pending.

## Phase 5H — pack selection and inventory notification deduplication

Done commits the built-in pack selection; Cancel/Escape does not. When no pack is selected, no new MusicManager track can start (including Next/Previous and automatic forward). A live track can finish normally and still supports pause/seek. This gates the entire managed background music source until custom sources are added; independently managed audio, jukeboxes and effects are untouched. Re-selecting Minecraft restores ordinary scheduling. No frequency or volume settings changed. Hide the transient Now Playing notification only while the enhanced inventory panel is visible. Native list arrows use transferable_list sprites and inactive reorder controls appear on the selected item. Import buttons remain disabled.

## Phase 6A — local catalog

Music Packs reads `tracks` on opening and Refresh. Single .ogg files and ordinary folders containing direct .ogg files appear in Available until selected. Selected entries can be reordered; Done saves the exact order, Cancel discards. File contents are not changed. Missing selected items remain visible until explicitly removed. Local playback and decoding are not active yet; the existing Minecraft selection continues to govern managed vanilla music. No ZIP extraction or recursive traversal.

## Local audio preparation (current)
The catalog accepts .ogg/.oga (Vorbis), .wav, .mp3, .flac (16/24-bit mono/stereo), .aif and .aiff (PCM). ZIP/folder packs remain available and originals are never modified. MP3 and FLAC use Java libraries; PCM uses Java Sound. Unsupported containers and encodings are rejected, and import supports authorized direct HTTPS files and static playlists. Prepared outputs are bounded to 256 MiB per conversion. No separate program needs to be installed. Existing geometry, selection, metadata, ordering and diagnostic UI remain unchanged.

## Phase 6I

Personal playback uses a shuffled cycle across enabled local sources, with no repeats before each track has been played once except explicit history replay. The catalog order remains saved; it no longer dictates local playback order. Vanilla alternation and history are retained. The medium and small toast use the same animated note color and sprite as large (gray when idle). On compact hover, title and note disappear together to expose controls. Header geometry uses the effective size, including adaptive inventory overlays.

## Phase 6J

Shuffle: On/Off in Music Toast settings, saved independently of pack selection. On uses the existing random personal cycle and vanilla alternation. Off follows the selected list from top to bottom, including Minecraft as one slot per cycle and alphabetical tracks inside packs. Up/down arrows affect ordered playback. Previous/Forward keeps exact history. URL editor under Available is an editable GUI preview only; Add remains disabled until link import is implemented.

## Phase 6K

Inventory and Shuffle share a row. Color and Music Packs share the following row. Both pack columns align their native scrollbar with the inside right edge, reserve a row gutter and retain independent scroll positions when entries change. The URL editor remains a prototype.
