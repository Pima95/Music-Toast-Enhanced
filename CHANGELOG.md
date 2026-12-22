# Music Toast Enhanced — Changelog

## [1.0.1] — 2026-12-22 (Minecraft 26.4 / 26.4.1; Fabric / NeoForge)

### Fixed
- Fixed the Music Packs menu on Minecraft 26.4.x, which could fail to open when the `MusicPacksScreen` class initialized a static `ItemStack` before item components were bound.
- Removed the problematic vanilla `ItemStack` fallback rendering from the menu.
- Displayed Minecraft's own `textures/item/music_disc_cat.png` for single tracks and `textures/block/jukebox_side.png` for music folders.
- Rendered the full 16×16 source texture enlarged to 32×32 without tiling or duplicating the image.

### Unchanged
- Original menu layout, selection/reordering, local music packs and HTTPS imports, optional user pack artwork.
- Java-only audio decoder; no bundled FFmpeg.
- Same 26.4.x multi-version compatibility range, including Minecraft 26.4 and 26.4.1, for both Fabric and NeoForge.

### Validation
- Source updated for both loaders. GitHub Actions build and in-game validation are required before publishing this version.
