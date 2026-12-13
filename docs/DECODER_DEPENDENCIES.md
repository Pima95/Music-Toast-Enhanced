# Multimedia dependency evaluation — 2026-12-13

The maintainer proposed using an existing Minecraft library instead of shipping our own FFmpeg platform archives.

- WATERMeDIA: Multimedia API: https://www.curseforge.com/minecraft/mc-mods/watermedia
- WATERMeDIA: Binaries: https://www.curseforge.com/minecraft/mc-mods/watermedia-binaries
- WATERMeDIA 3.0.4 stable lists 1.21.1, 1.21.11 and 26.1.2/26.2/26.3, among older versions, but not 1.21.6 on its actual file page: https://www.curseforge.com/minecraft/mc-mods/watermedia/files/9982138
- A historical Binaries alpha for 1.21.6 exists: https://www.curseforge.com/minecraft/mc-mods/watermedia-binaries/files/7365721. A compatible, stable API/binaries pair for 1.21.6 has not been established.
- The upstream CodecsAPI is experimental; upstream explicitly discourages relying on it in mods for now. Binaries provides native libraries, not a supported standalone ffmpeg CLI contract. https://github.com/SrRapero720/watermedia
- MediaPlayer supports 1.20.1 and 1.21–1.21.1: https://modrinth.com/mod/mediaplayer/versions
- FFmpegLib lists NeoForge 1.21.1: https://www.curseforge.com/minecraft/mc-mods/ffmpeg-lib/files/all

Decision: do not introduce a mandatory media mod dependency yet. Retain the current native Minecraft music scheduling, history, volume, pause and seek. Keep the separately executed packaged converter pending bundled-only tests and license/source review. Reevaluate WATERMeDIA for future ports, including authorized link media, once a compatible stable codec adapter and its licensing conditions have been verified.

The Windows bundled-codec test on commit 43d6ca7 and Linux CI both failed before conversion because the test's embedded MP3 fixture contained invalid Base64. Replace it with a genuinely encoded synthetic 0.25-second MP3, verified by a SHA-256 assertion; test output durations accordingly. Successful extraction of the bundled decoder does not establish successful playback.

## Follow-up verification

Commit de1a715 passed fixture validation on Linux but failed when launching the packaged executable because libpulse.so.0 was absent on the CI runner. Install its OS-level runtime dependencies in Linux CI and verify the packaged executable independently on Windows for both loaders. This does not install an external FFmpeg or bypass the codec test. A Linux desktop may need compatible OS runtime libraries. No new required Minecraft mod dependency has been selected.

## Maintainer decision

Do not use WATERMeDIA or another media mod as a mandatory dependency. Keep the multimedia decoder integrated into Music Toast Enhanced; public redistribution and platform validation remain release gates. Future link support should reuse the existing local pipeline where practical.
