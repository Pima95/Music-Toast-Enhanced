# Music Toast Enhanced

<p align="center">
  <img src="branding/logo.png" alt="Music Toast Enhanced" width="720">
</p>

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

A lightweight client-side Minecraft mod that adds previous, play/pause and next controls to the vanilla music toast in the pause menu.

This branch targets Minecraft 1.21.9 and 1.21.10, Fabric and NeoForge, Java 21. The main branch remains on Minecraft 1.21.6. Separate build variants are used until cross-version binary and gameplay compatibility is verified.

**Status:** `1.0.0` port candidate (not a public release) — the maintainer validated position and size options. The maintainer validated the previous palette and pack UI. Idle toast, frameless palette and native-style music pack lists are implemented. Inventory notification deduplication and built-in pack playback gating are implemented for testing; local multi-format catalog discovery, ZIP packs with custom icons, and pack selection are implemented for testing. Local playback has been validated using external FFmpeg. Development builds now package a portable decoder for supported desktop platforms, with no separate FFmpeg installation intended (Linux requires compatible OS shared libraries). Packaged decoder tests and [distribution review](docs/DECODER_LICENSES.md) are pending. Configurable keybindings remain planned. See [settings roadmap](docs/TOAST_SETTINGS.md).

Standard resource packs and mods using Minecraft's MusicManager are supported by design; see [custom music compatibility](docs/CUSTOM_MUSIC.md) for scope and pending integration tests. Independent music players are not automatically controlled.

See [the approved roadmap](docs/ROADMAP.md), [design](docs/DESIGN.md) and [build instructions](docs/BUILDING.md).

## Project identity

The public name, mod ID (`musictoastenhanced`), Java packages, resource namespace and build artifact names now use the Music Toast Enhanced identity. The repository has been renamed to Pima95/Music-Toast-Enhanced. Remove old development JARs before installing the renamed build. The extended logo has been updated with the new name.

## License

Music Toast Enhanced is licensed under the Apache License, Version 2.0 (Apache-2.0). See [LICENSE](LICENSE). Third-party components retain their respective licenses. Development builds include FFmpeg from JavaCPP Presets as a separate executable; see [third-party notices](THIRD_PARTY_NOTICES.md) and [decoder distribution requirements](docs/DECODER_LICENSES.md).

## Release hold

Feature development is frozen. No public release until all security, stability, distribution and target-version validation gates are complete and explicitly approved by the maintainer. See [release gates](docs/RELEASE_GATES.md) and [security audit](docs/SECURITY_AUDIT.md). Development builds are not security-certified.
