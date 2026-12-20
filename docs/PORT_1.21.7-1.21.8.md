# Minecraft 1.21.7 / 1.21.8 port

Base: `32568a141d6c8ca4d2ee67c5951a400d39146daa`, mod version 1.0.0, Minecraft 1.21.6 on main. No additional branch or release. Java 21 and Gradle 8.14.3 retained.

| Minecraft | Fabric Loader | Fabric API | NeoForge |
|---|---|---|---|
| 1.21.7 (default) | 0.16.14 | 0.129.0+1.21.7 | 21.7.25-beta |
| 1.21.8 | 0.16.14 | 0.129.0+1.21.8 | 21.8.9 |

Both versions share the same source and assets. The selected Minecraft version is written into loader metadata and artifact names; each JAR is restricted to its own game version. Four build jobs check the four combinations. Do not claim a universal JAR until binary compatibility is demonstrated.

Reviewed the official Mojang client mappings for 1.21.6, 1.21.7 and 1.21.8: no removed or changed named members matching the source references in directly imported Minecraft classes were detected. This is a static screen, not proof of mixin injection points or runtime behavior. See the [Fabric migration notes](https://fabricmc.net/2025/06/15/1216.html), [NeoForge 1.21.7 primer](https://docs.neoforged.net/primer/docs/1.21.7/) and [1.21.8 primer](https://docs.neoforged.net/primer/docs/1.21.8/).

FFmpeg archives, archive hash baseline, decoder code, import limits, GUI assets and isolation tests are unchanged. Existing platform checks continue with the default 1.21.7; the 1.21.8 loader builds also run their normal check tasks.

## Acceptance checklist (each Minecraft version and loader)

- [ ] Successful build and regression checks in CI.
- [ ] Client startup, no mixin failures in latest.log.
- [ ] Vanilla music, Next/Previous, pause/resume, seeking and natural transition.
- [ ] Toast in title/pause/inventory/gameplay, all sizes and positions; options persist.
- [ ] Existing local music packs, local WAV/OGG and conversion of MP3/MP4; HTTPS import with authorized media.
- [ ] Resource reload, world transitions and clean exit; check Windows event log if conversion fails.

Use disposable test worlds and game profiles. Existing Windows AppContainer test procedure and explicitly trusted broker hash remain applicable. See BUILDING.md for commands. No public release authorized.
