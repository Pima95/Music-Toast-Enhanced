# Music Toast Enhanced

<p align="center">
  <img src="branding/logo.png" alt="Music Toast Enhanced" width="720">
</p>

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

A lightweight client-side Minecraft mod that adds previous, play/pause and next controls to the vanilla music toast in the pause menu.

Initial target: Minecraft 1.21.6, Fabric and NeoForge, Java 21. Both loaders are first-class targets. Later Minecraft releases will be ported in order; older releases are deferred.

**Status:** 1.0.0 — Java-only audio preparation in development. Vanilla and compatible OGG Vorbis/WAV playback are preserved; MP3, FLAC (16/24-bit mono/stereo) and PCM AIFF/WAV are supported by Java decoders. Other codecs and video containers are not supported. No executable installation or download.

Standard resource packs and mods using Minecraft's MusicManager are supported by design; see [custom music compatibility](docs/CUSTOM_MUSIC.md) for scope and pending integration tests. Independent music players are not automatically controlled.

See [the approved roadmap](docs/ROADMAP.md), [design](docs/DESIGN.md) and [build instructions](docs/BUILDING.md).

## Project identity

The public name, mod ID (`musictoastenhanced`), Java packages, resource namespace and build artifact names now use the Music Toast Enhanced identity. The repository has been renamed to Pima95/Music-Toast-Enhanced. Remove old development JARs before installing the renamed build. The extended logo has been updated with the new name.

## License

Music Toast Enhanced is licensed under the Apache License, Version 2.0 (Apache-2.0). See [LICENSE](LICENSE). Third-party components retain their respective licenses. See [third-party notices](THIRD_PARTY_NOTICES.md).

## Release hold

Feature development is frozen. No public release until all security, stability, distribution and target-version validation gates are complete and explicitly approved by the maintainer. See [release gates](docs/RELEASE_GATES.md) and [security audit](docs/SECURITY_AUDIT.md). Development builds are not security-certified.
