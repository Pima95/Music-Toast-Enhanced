# Changelog — Music Toast Enhanced

## [1.0.1] — 2026-12-22 (Minecraft 26.2, Fabric / NeoForge)

### Fixed
- Fixed the Music Packs button opening a screen that could crash or fail to initialize on Minecraft 26.x because an `ItemStack` was constructed as a static field before item components were bound.
- Replaced fallback item-model rendering for local tracks and folders with Minecraft's own textures: `minecraft:textures/item/music_disc_cat.png` for individual tracks and `minecraft:textures/block/jukebox_side.png` for folders.
- Correctly scale the source 16×16 vanilla textures to the menu's 32×32 icon slots, without repeating tiles.

### Unchanged
- No custom disc/jukebox PNG assets, no static or runtime `ItemStack` for these fallback icons.
- Existing pack icons, selection, imports, music playback, Java-only audio decoder, screen layout, and supported loaders remain unchanged.
- Minecraft support for this branch is 26.2 only; both Fabric and NeoForge receive mod version 1.0.1 from `gradle.properties`.

### Validation
- Source change committed for both loaders. Build and interactive client testing required before publication; do not treat successful compilation alone as runtime verification.
