# Better Music Toast

<p align="center">
  <img src="branding/logo.png" alt="Better Music Toast" width="720">
</p>

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

A lightweight client-side Minecraft mod that adds previous, play/pause and next controls to the vanilla music toast in the pause menu.

Initial target: Minecraft 1.21.6, Fabric and NeoForge, Java 21. Both loaders are first-class targets. Later Minecraft releases will be ported in order; older releases are deferred.

**Status:** `0.3.0-dev` — Phase 2 in progress. Passive tracking passed both loader CI builds and the maintainer's initial in-game test. Next and context-local repeat reduction passed the maintainer's gameplay test and both loader CI builds. Previous passed the maintainer's initial test. Forward history restoration, automatic historical continuation and channel-local pause/resume are implemented for smoke testing; the final UI and progress bar are pending.

See [the approved roadmap](docs/ROADMAP.md), [design](docs/DESIGN.md) and [build instructions](docs/BUILDING.md).

## License

Better Music Toast is licensed under the Apache License, Version 2.0 (Apache-2.0). See [LICENSE](LICENSE). Third-party components retain their respective licenses.
