# Better Music Toast

<p align="center">
  <img src="branding/logo.png" alt="Better Music Toast" width="720">
</p>

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

A lightweight client-side Minecraft mod that adds previous, play/pause and next controls to the vanilla music toast in the pause menu.

Initial target: Minecraft 1.21.6, Fabric and NeoForge, Java 21. Both loaders are first-class targets. Later Minecraft releases will be ported in order; older releases are deferred.

**Status:** `0.5.0-dev` — Phase 4 progress validated by the maintainer. Interactive seeking passed the maintainer's gameplay test and both loader CI builds. Refined seek thumb and custom music title fallback await testing. Default-enabled vanilla toast still needs a fresh-profile test. Configurable bindings and sound-menu settings remain pending.

Standard resource packs and mods using Minecraft's MusicManager are supported by design; see [custom music compatibility](docs/CUSTOM_MUSIC.md) for scope and pending integration tests. Independent music players are not automatically controlled.

See [the approved roadmap](docs/ROADMAP.md), [design](docs/DESIGN.md) and [build instructions](docs/BUILDING.md).

## License

Better Music Toast is licensed under the Apache License, Version 2.0 (Apache-2.0). See [LICENSE](LICENSE). Third-party components retain their respective licenses.
