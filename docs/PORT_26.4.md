# Minecraft 26.4 and 26.4.1 — Java-only audio port

Preserves Minecraft 26.4-series GUI/HUD, SDL input, recipe book, TextureResources/ExternalTextureProvider, sound-instance resolution and mixin changes from the original `mc26.4` branch, while replacing FFmpeg with the Java-only audio implementation tested on 1.21.11 and ported through 26.3 (JLayer, jFLAC, Java Sound and native Vorbis). Java 25; Gradle Wrapper 9.8.1; Fabric Loom 1.19.7 (non-remapping); Fabric Loader 0.20.1; ModDevGradle 2.0.151.

| Minecraft | Fabric API | NeoForge |
| --- | --- | --- |
| 26.4 | 0.169.4+26.4 | 26.4.0.34-beta |
| 26.4.1 (default) | 0.170.0+26.4.1 | 26.4.1.4-beta |

The 26.4 GUI uses GuiPipeline.TEXTURED and extractor-owned mouse coordinates. Recipe book uses container widget bounds and child rectangles; external texture and NativeImage resources need explicit cleanup. The 26.3 SDL input fixes remain and weighted empty sound events may return null. Do not copy previous branch GUI/mixins over 26.4.

Supported audio: OGG Vorbis, PCM WAV/AIFF, Java MP3 and 16/24-bit FLAC. AAC/M4A/MP4/MOV/Opus/WMA/WebM are not accepted as music. FFmpeg subprocess isolation and old executable distribution are removed.

CI checks both Minecraft targets, both loaders and Linux/Windows/macOS with Java 25, codec and controller tests, and executable scans. Full CI is distinct from live gameplay testing.

## In-game acceptance
- [ ] Start both loaders for both Minecraft versions and check mixins / loader-specific issues.
- [ ] SDL keyboard, hide/show, pause/play, seek/next/previous, GUI/HUD/menu/pause/inventory overlays and recipe book interactions.
- [ ] Texture upload/release, pack icons, color palette rendering and resource reload.
- [ ] MP3/FLAC/WAV/AIFF/native OGG, ZIP albums, local and authorized HTTPS imports.
- [ ] Music events, resource reloads, silent biome, world changes, shutdown and memory usage.
- [ ] Dependency-license and in-process Java decoder review before public distribution.

Build success alone is not a release approval.
