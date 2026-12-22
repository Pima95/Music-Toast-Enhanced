# Music Toast Enhanced — Changelog

## [1.0.1] — 2026-12-22 (Minecraft 26.3; Fabric / NeoForge)

### Fixed
- Fixed the Music Packs menu on Minecraft 26.3, where static `ItemStack` initialization could fail before item components are bound.
- Replaced fallback item-model rendering with Minecraft's own `textures/item/music_disc_cat.png` for single tracks and `textures/block/jukebox_side.png` for folders, without adding custom textures.
- Corrected 16×16 source texture scaling to 32×32 without repeating the texture four times.

### Unchanged
- Playlist management, selected packs and import controls; existing optional music pack icons remain supported.
- Java-only audio decoder, with no FFmpeg executable.
- Both Fabric and NeoForge, Java 25; Minecraft 26.3 remains the sole supported game version on this branch.

### Verification
- Source changes committed; compilation and in-game validation are still required before publication.
