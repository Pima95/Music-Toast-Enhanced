# Music Toast Enhanced

<p align="center">
  <img src="common/src/main/resources/assets/bettermusictoast/icon.png" alt="Music Toast Enhanced" width="128">
</p>

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

A lightweight client-side Minecraft mod that adds previous, play/pause and next controls to the vanilla music toast in the pause menu.

Initial target: Minecraft 1.21.6, Fabric and NeoForge, Java 21. Both loaders are first-class targets. Later Minecraft releases will be ported in order; older releases are deferred.

**Status:** `0.5.0-dev` — Phase 4 progress validated by the maintainer. Interactive seeking passed the maintainer's gameplay test and both loader CI builds. Refined seek thumb and custom music title fallback await testing. Default-enabled vanilla toast still needs a fresh-profile test. Music Toast settings submenu is implemented for initial testing; configurable bindings remain pending.

Standard resource packs and mods using Minecraft's MusicManager are supported by design; see [custom music compatibility](docs/CUSTOM_MUSIC.md) for scope and pending integration tests. Independent music players are not automatically controlled.

See [the approved roadmap](docs/ROADMAP.md), [design](docs/DESIGN.md) and [build instructions](docs/BUILDING.md).

## Project identity

Formerly Better Music Toast. The public name, Gradle project and build artifact names are now Music Toast Enhanced. The existing internal mod ID and resource namespace (`bettermusictoast`) are intentionally retained in this increment for compatibility. The square icon is unchanged; the extended logo still needs its lettering updated. Repository rename is performed by the owner in GitHub Settings.

## License

Music Toast Enhanced is licensed under the Apache License, Version 2.0 (Apache-2.0). See [LICENSE](LICENSE). Third-party components retain their respective licenses.
