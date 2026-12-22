# Minecraft 1.21.11 — Java audio port

Source: proven Java-only audio decoder code from the Minecraft 1.21.9/1.21.10 port, combined with the original 1.21.11 Minecraft-specific GUI, input, MusicManager and mixin changes. The port retains the 1.21.11 native music toast behavior and environmental gain routing; it does not revert to 1.21.9 APIs.

| Item | Version |
|---|---|
| Minecraft | 1.21.11 |
| Java | 21 |
| Fabric Loader | 0.18.6 |
| Fabric Loom | 1.14.10 |
| Fabric API | 0.141.7+1.21.11 |
| NeoForge | 21.11.48 |
| Gradle wrapper | 9.2.1 |

Java audio: OGG Vorbis, PCM WAV/AIFF, MP3 via JLayer and 16/24-bit FLAC via jFLAC. Old FFmpeg archives, executable installation, native sandbox and process-based decoders are excluded. Unsupported MP4/MOV/M4A/AAC/Opus/WMA/WebM are not advertised. The 1.21.9-only NeoForge Mods screen workaround is not brought into 1.21.11.

## Build and verification

- `./gradlew clean build` — Java 21, both loaders.
- GitHub Actions: Fabric and NeoForge builds on Linux, Windows and macOS; Java codec regressions; recursive scan of JARs for native executables and scripts.

## Maintainer acceptance

- [ ] Start both loaders without mixin errors; verify Mods list, search and sorting.
- [ ] Native music settings NEVER/PAUSE/PAUSE_AND_TOAST, mute/environmental gain and native/non-native transitions.
- [ ] All HUD/toast positions/sizes, title/pause/inventory overlays, color and controls.
- [ ] Local files and ZIP playlists: OGG/WAV/MP3/FLAC/AIFF, authorized HTTPS import.
- [ ] Pause/resume, previous/next, seek, game world changes, resource reload and shutdown.
- [ ] Complete Java in-process decoder security, dependency-license and publishing review.

Green CI builds are not a substitute for in-game tests or permission to publish.
