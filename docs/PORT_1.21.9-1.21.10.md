# Minecraft 1.21.9 / 1.21.10 — Java audio port

Source: Java-only decoder migration from validated 1.21.7 / 1.21.8 branch. The existing game-version-specific mixins, GUI input handling and NeoForge 1.21.9 mod-list compatibility fix are retained. The NeoForge 1.21.9 mixin is packaged only in its game variant and verified during check. This port does not modify the gameplay UI implementation.

| Minecraft | Fabric Loader | Fabric API | NeoForge | Java |
|---|---|---|---|---|
| 1.21.9 (default) | 0.17.2 | 0.134.1+1.21.9 | 21.9.16-beta | 21 |
| 1.21.10 | 0.17.2 | 0.134.1+1.21.10 | 21.10.64 | 21 |

Fabric Loom 1.11.8; ModDevGradle 2.0.148. Both loaders target exactly one game patch per build.

- `./gradlew clean build` — Minecraft 1.21.9.
- `./gradlew clean build -Pminecraft_version=1.21.10` — Minecraft 1.21.10.

Audio: native OGG Vorbis, Java Sound PCM WAV/AIFF, Java MP3 (JLayer) and 16/24-bit FLAC (jFLAC). No FFmpeg, external programs, bundled executable, automatic download or process isolation. Unsupported AAC/M4A/MP4/MOV/Opus/WMA/WebM are not accepted as music.

CI checks 2 Minecraft versions x 2 loaders x 3 operating systems, runs codec regressions and scans packaged JARs recursively for executables and scripts. Publishing still requires security, licensing and in-game acceptance.

## In-game tests

- [ ] Both loaders and both game versions start without mixin errors; verify Mods list, search and sorting in NeoForge 1.21.9.
- [ ] Vanilla music, HUD, title/pause/inventory overlay and every toast configuration.
- [ ] MP3/FLAC/WAV/AIFF and OGG, direct file and folder/ZIP playlist, HTTPS import.
- [ ] Previous, next, pause/resume, seeking, resource reload and shutdown.

No public release authorized by this port.
