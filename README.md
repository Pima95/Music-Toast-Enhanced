# Better Music Toast

<p align="center">
  <img src="branding/logo.png" alt="Better Music Toast" width="720">
</p>

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

A lightweight client-side Minecraft mod that adds previous, play/pause and next controls to the vanilla music toast in the pause menu.

Initial target: Minecraft 1.21.6, Fabric and NeoForge, Java 21. Both loaders are first-class targets. Later Minecraft releases will be ported in order; older releases are deferred.

**Status:** `0.4.0-dev` — Phase 3 in progress. Both loader CI builds for Phase 2 passed and the maintainer reports the controls work in game. Native pause-menu toast controls are implemented; the first runtime test showed no visible controls, and the top-edge fix confirmed interception and a false pause-title collision has now been corrected, pending retest. Progress and configurable bindings remain pending.

See [the approved roadmap](docs/ROADMAP.md), [design](docs/DESIGN.md) and [build instructions](docs/BUILDING.md).

## License

Better Music Toast is licensed under the Apache License, Version 2.0 (Apache-2.0). See [LICENSE](LICENSE). Third-party components retain their respective licenses.
