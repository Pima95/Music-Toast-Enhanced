# Java codec migration release gate
- [x] Preserve previous implementation in backup branch.
- [x] Replace runtime executable conversion with pure Java MP3/FLAC/PCM decoding and native OGG.
- [ ] Green Fabric and NeoForge builds on CI (Linux, Windows, macOS).
- [ ] Inspect both nested release artifacts, retain library provenance and LGPL corresponding source.
- [ ] Maintainer tests in both clients: vanilla, native OGG/WAV, MP3, FLAC, AIFF, folder and ZIP playlists, HTTPS import and controls.
- [ ] Review in-process parser attack surface, malformed inputs, cancellation, limits and memory. Historical process sandbox results do not establish Java decoder safety.
- [ ] Update publishing metadata to remove unsupported codecs; port only after maintainer approval.
No release is implied by a green build.
