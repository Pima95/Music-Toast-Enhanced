# Minecraft 26.3 — Java-only audio port

Preserves Minecraft 26.3-specific GUI/HUD, SDL input, sound-instance resolution, mixin and input adaptations from the original `mc26.3` branch, while replacing FFmpeg with the Java-only audio implementation tested on 1.21.11 and ported to 26.1/26.2 (JLayer, jFLAC, Java Sound and native Vorbis). Java 25; Gradle Wrapper 9.6.1; Fabric Loom 1.17.21 (non-remapping); Fabric Loader 0.20.1; Fabric API 0.170.0+26.3; NeoForge 26.3.0.119; ModDevGradle 2.0.151.

Minecraft 26.3 uses SDL input, scancodes and modifier masks instead of GLFW. Native folder opening uses Blaze3D.openPath; resource pack icon loading uses Pack.openMetadata; sound selection uses getOrResolve. Do not copy 26.2 mixins or input helpers over 26.3 sources. The FFmpeg task suite, executable installers and native archives are excluded.

Supported audio: OGG Vorbis, PCM WAV/AIFF, Java MP3 and 16/24-bit FLAC. AAC/M4A/MP4/MOV/Opus/WMA/WebM are not accepted as music.

CI checks Fabric and NeoForge on Linux, Windows and macOS with a Java 25 runtime, codec and controller tests, and executable scans. Previous 26.2 Windows CI failed because its runner tried provisioning JDK 21; this issue is separated from 26.3 source compatibility.

## In-game acceptance
- [ ] Start both loaders for 26.3 with matching dependencies, and check startup logs for mixin targets.
- [ ] SDL keyboard combinations and modifiers, GUI/HUD/menu/pause/inventory overlays, fold/unfold, and seek/next/previous.
- [ ] OGG/WAV/MP3/FLAC/AIFF, single tracks, folders, ZIP playlists and authorized HTTPS imports.
- [ ] Native music events, weighted sound choices, resource reloads, silent biome, world changes, shutdown and memory usage.
- [ ] Dependency-license and in-process Java decoder review before public distribution.

Build success alone is not a release approval.
