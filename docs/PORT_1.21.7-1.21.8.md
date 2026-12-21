# Minecraft 1.21.7 / 1.21.8 — Java audio port

Both versions use the shared Java audio implementation from the tested Minecraft 1.21.6 main branch (MP3 via JLayer, FLAC via jFLAC, PCM WAV/AIFF via Java Sound, native OGG Vorbis). The old FFmpeg runtime, bundled platform archives, executable sandbox/broker and native integration are absent from this tree. Unsupported MP4/MOV/AAC/M4A/Opus/WMA/WebM are not advertised or accepted.

| Minecraft | Fabric API | NeoForge | Java |
|---|---|---|---|
| 1.21.7 (default) | 0.129.0+1.21.7 | 21.7.25-beta | 21 |
| 1.21.8 | 0.129.0+1.21.8 | 21.8.9 | 21 |

Fabric Loader 0.16.14; Fabric Loom 1.10.5; ModDevGradle 2.0.148. Both Minecraft versions are compiled and tested separately on both loaders with the exact selected metadata. The vanilla GUI/mixin implementation is shared with the verified previous port; no graphics changes introduced by the decoder migration.

## Build and verification

- `./gradlew clean build` — defaults to Minecraft 1.21.7.
- `./gradlew clean build -Pminecraft_version=1.21.8` — Minecraft 1.21.8.
- The CI matrix checks both loaders on Linux, Windows and macOS, runs Java audio regressions, and rejects executable payloads recursively inside release JARs.
- The decoder is in-process; green builds do not complete security or gameplay acceptance tests.

## Maintainer acceptance

- [ ] Start both loaders on 1.21.7 and 1.21.8 with matching Fabric API or NeoForge.
- [ ] Native music, OGG/WAV, converted MP3/FLAC/AIFF, local folder and ZIP playlists, HTTPS import.
- [ ] Toast controls: fold/unfold, pause/resume, previous/next, seek, track change.
- [ ] Check crash logs, menu overlays, resource reload and shutdown.
- [ ] Complete in-process Java decoder review and publishing/licensing gates.
