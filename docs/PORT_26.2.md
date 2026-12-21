# Minecraft 26.2 — Java-only audio port

Preserves Minecraft 26.2-specific GUI/HUD, sound, mixin and input adaptations from the original `mc26.2` branch, while replacing FFmpeg with the Java-only audio implementation tested on 1.21.11 and ported to 26.1 (JLayer, jFLAC, Java Sound and native Vorbis). Java 25; Gradle Wrapper 9.5.1; Fabric Loom 1.17.21 (non-remapping); Fabric Loader 0.20.1; Fabric API 0.161.2+26.2; NeoForge 26.2.0.95; ModDevGradle 2.0.151.

Minecraft 26.2 moves current screens and transitions to Gui and HUD hooks to Hud; preserve 26.2's own mixins and inventory accessors. The legacy 26.1/26.2 FFmpeg task suite, executable installers and native archives are excluded.

Supported audio: OGG Vorbis, PCM WAV/AIFF, Java MP3 and 16/24-bit FLAC. AAC/M4A/MP4/MOV/Opus/WMA/WebM are not accepted as music.

CI checks Fabric and NeoForge on Linux, Windows and macOS with a Java 25 runtime, codec and controller tests, and executable scans. The 26.1 precursor had Windows CI failures due to CI trying to resolve JDK 21; this branch requires Java 25 consistently and checks Java toolchain tasks before packaging.

## In-game acceptance
- [ ] Start both loaders for 26.2 with matching dependencies, and check startup logs for mixin targets.
- [ ] Vanilla music, environmental gain and sound settings, GUI/HUD/menu/pause/inventory overlays, fold/unfold, and seek/next/previous.
- [ ] OGG/WAV/MP3/FLAC/AIFF, single tracks, folders, ZIP playlists and authorized HTTPS imports.
- [ ] Resource reloads, silent biome, world changes, shutdown and memory usage.
- [ ] Dependency-license and in-process Java decoder review before public distribution.

Build success alone is not a release approval.
