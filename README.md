# Music Toast Enhanced

<p align="center">
  <img src="common/src/main/resources/assets/musictoastenhanced/icon.png" alt="Music Toast Enhanced" width="128">
</p>

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

A lightweight client-side Minecraft mod that adds previous, play/pause and next controls to the vanilla music toast in the pause menu.

Initial target: Minecraft 1.21.6, Fabric and NeoForge, Java 21. Both loaders are first-class targets. Later Minecraft releases will be ported in order; older releases are deferred.

**Status:** `0.5.0-dev` — Phase 4 progress validated by the maintainer. Interactive seeking passed the maintainer's gameplay test and both loader CI builds. Refined seek thumb and custom music title fallback await testing. Default-enabled vanilla toast still needs a fresh-profile test. Music Toast settings submenu is implemented for initial testing; configurable bindings remain pending.

Standard resource packs and mods using Minecraft's MusicManager are supported by design; see [custom music compatibility](docs/CUSTOM_MUSIC.md) for scope and pending integration tests. Independent music players are not automatically controlled.

See [the approved roadmap](docs/ROADMAP.md), [design](docs/DESIGN.md) and [build instructions](docs/BUILDING.md).

## Project identity

The public name, mod ID (`musictoastenhanced`), Java packages, resource namespace and build artifact names now use the Music Toast Enhanced identity. The repository has been renamed to Pima95/Music-Toast-Enhanced. Remove old development JARs before installing the renamed build. The extended logo is being updated.

## License

Music Toast Enhanced is licensed under the Apache License, Version 2.0 (Apache-2.0). See [LICENSE](LICENSE). Third-party components retain their respective licenses.
