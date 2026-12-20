# Minecraft 1.21.9 / 1.21.10 port

Base: `3fc54e48539f00e476662a21dd5c706856ee6b59`. Maintainer confirmed 1.21.7 and 1.21.8 in game. Mod version 1.0.0, Java 21, existing branch only.

| Minecraft | Fabric Loader | Fabric API | NeoForge |
|---|---|---|---|
| 1.21.9 (default) | 0.17.2 | 0.134.1+1.21.9 | 21.9.16-beta |
| 1.21.10 | 0.17.2 | 0.134.1+1.21.10 | 21.10.64 |

Fabric Loom 1.11.8; shared sources with exact-version JAR variants. [Fabric migration notes](https://fabricmc.net/2025/09/23/1219.html), [NeoForge 1.21.9 primer](https://docs.neoforged.net/primer/docs/1.21.9/), [1.21.10 primer](https://docs.neoforged.net/primer/docs/1.21.10/).

Adapted native mouse/key event signatures and forwarding (including double-click state and modifiers), button press callbacks, seek capture, color picker, selection-list content rendering and screen deferred-element hook. Verified the three mouse redirect invocation descriptors and the screen deferred-element call in vanilla 1.21.9 bytecode. The 1.21.9 to 1.21.10 named-member comparison found no removed members matching the directly imported classes and source references. This is not a runtime test. Audio logic, decoder archives, isolation, media quotas, assets and layout rules remain unchanged.

Run `./gradlew :fabric:runClient` or `./gradlew :neoforge:runClient` for 1.21.9. For 1.21.10 append `"-Pminecraft_version=1.21.10"` (quote the whole property in PowerShell). Use disposable test profiles and worlds.

## Acceptance checklist

- [ ] Four build/test jobs and metadata checks.
- [ ] Launch each version/loader, confirm no mixin failures.
- [ ] All toast sizes/corners, folds, title/pause/inventory HUD, native advancement and potion positions.
- [ ] Click/drag/release seek, previous/next/play, keyboard navigation, selection and reorder of music packs, icon hitboxes, color picker and sliders.
- [ ] Local WAV/OGG, MP3 conversion, HTTPS authorized import, resource reload, clean exit.

No release authorized.

Initial CI detected the renamed `Window.handle()` accessor and a binary-patch checksum mismatch in NeoForge 21.10.63. Corrected the accessor and pinned 21.10.64, whose upstream changelog fixes the joined-patch base. No checksum checks disabled.
