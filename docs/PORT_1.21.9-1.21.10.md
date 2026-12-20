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

## Runtime follow-up — 2026-12-20

Maintainer's NeoForge 1.21.9 log shows `UnsupportedOperationException` in `ModListScreen.tick` (line 316), when the native Mods screen sorts the list returned by `Stream.toList()` in `reloadMods`. Verified the official 21.9.16-beta sources and that 21.10.64 already creates a mutable list upstream. The 1.21.9 NeoForge variant alone registers a client compatibility mixin that copies the filtered list at `reloadMods` return; it does not alter filtering, sorting, or the global mod list. The Gradle check verifies class, configuration and TOML registration are present only in the affected variant. Re-test opening Mods, changing sort order, searching and clearing search.

Fabric 1.21.10 supplied log shows 17 playable local tracks, successful Next transitions and normal shutdown; no fatal exception was recorded. Both logs contain Realms/authentication 401 warnings from the development session, not the cause of the reported crash. No Fabric runtime change is indicated by these logs. If a separate Fabric crash persists, capture its actual crash report or complete console output.

## Windows clean build follow-up — 2026-12-20

Maintainer's combined clean build: NeoForge completed all regression checks and actual FFmpeg conversions; Fabric failed at the preliminary executable `-version` probe, before testing media. Both verified native archives against the same SHA-256 baseline. The former 15-second probe conflated timeout and nonzero exit; the exact cause cannot be established from the old generic error. The successful NeoForge run and green CI Windows codec job do not establish that the local machine cannot have an intermittent decoder startup failure.

Serialize the two bundledCodecTest tasks via a shared Gradle build service (compilation remains parallel). Run fixed version and fixture-generation probes with closed stdin, bounded captured output, a 60-second timeout, explicit exit/hex diagnostics and process cleanup. No skipped test, ignored exit code, security exception or runtime decoder change. Re-run both loader tests for each Minecraft target; if a probe still fails, report its numeric status or timeout and corresponding Windows event.

Windows CI follow-up: Fabric's improved version probe and bundled codec conversions passed. The separate experimental decoderPolicyTest failed deleting a redirected temporary diagnostics file (Windows sharing violation). Replace the diagnostics file with a bounded pipe reader, preserving the 20-second process deadline, 64 KiB diagnostic cap, 1 MiB output cap and all positive/negative policy assertions. The candidate allowlist remains experimental and disabled in gameplay.
