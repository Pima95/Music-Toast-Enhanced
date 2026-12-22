# Minecraft 26.1, 26.1.1 and 26.1.2 — Java-only audio port

Preserves Minecraft 26.1-series GUI, sound, mixin and input adaptations from the original `mc26.1` branch, while replacing FFmpeg with the vetted Java-only audio implementation from the 1.21.11 port (JLayer, jFLAC, Java Sound and native Vorbis). Java 25; Gradle 9.2.1; Fabric Loom 1.15.5 (non-remapping); Fabric Loader 0.19.5; ModDevGradle 2.0.148.

| Minecraft | Fabric API | NeoForge |
| --- | --- | --- |
| 26.1 | 0.145.1+26.1 | 26.1.0.19-beta |
| 26.1.1 | 0.145.4+26.1.1 | 26.1.1.15-beta |
| 26.1.2 | 0.155.5+26.1.2 | 26.1.2.130 |

Supported audio: OGG Vorbis, PCM WAV/AIFF, Java MP3 and 16/24-bit FLAC. Unsupported AAC/M4A/MP4/MOV/Opus/WMA/WebM are rejected; automatic downloads, external FFmpeg processes and bundled native code are removed. Java decoder validation remains in-process, so legacy FFmpeg process-isolation assumptions are not inherited.

CI matrix includes all three game versions, both loaders and Linux/Windows/macOS, running controller regression tests, codec fixtures, packaging checks and recursive executable scans.

## In-game acceptance
- [ ] Start both loaders for 26.1, 26.1.1 and 26.1.2 with matching dependencies, and check startup logs for mixin targets.
- [ ] Native music events, environmental volume, overlay geometry (title/pause/inventory/HUD), seeking, fold/peek behavior and keybindings.
- [ ] MP3, FLAC, WAV, AIFF, native OGG; single files, folders, ZIP playlists and authorized HTTPS imports.
- [ ] Pause/resume, previous/next, track switches, reloads and shutdown; check for decoder failure diagnostics and memory pressure.
- [ ] Review third-party license notices, in-JVM decoder attack surface and publish gates before distributing.

Build success alone is not a release approval.
