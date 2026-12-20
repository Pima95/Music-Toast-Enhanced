# Minecraft 26.1 series port

Base: maintainer-validated 1.21.11 commit `d8a98bffcf46c265045a6168e5196e1973eb6fe0`.
Mod 1.0.0, Java 25, Gradle 9.2.1, Loom 1.15.5 (non-remapping), Fabric Loader 0.19.5, NeoForge ModDev 2.0.148.
Existing `mc26.1` branch only; no release.

| Minecraft | Fabric API | NeoForge |
| --- | --- | --- |
| 26.1 | 0.145.1+26.1 | 26.1.0.19-beta |
| 26.1.1 | 0.145.4+26.1.1 | 26.1.1.15-beta |
| 26.1.2 | 0.155.5+26.1.2 | 26.1.2.130 |

NeoForge upstream metadata provides only beta builds for 26.1 and 26.1.1.
Each target builds its own loader-specific JAR with exact Minecraft metadata.
Migration: unobfuscated Minecraft, extraction-based GUI rendering, renamed vanilla toast and widget hooks; bounded hex draft still requires a valid color before applying.
Carry forward the serialized bundled codec tests and bounded subprocess diagnostics from the 1.21.9–1.21.10 branch; decoder runtime and archive hashes remain unchanged.

Local checks: common sources and both loader entrypoints compile against the official client and loader APIs with JDK 25 for every target. Static bytecode checks found all 46 injection/redirect/accessor/invoker method and instruction targets per version. Shared history, policy, toast sprite and system FFmpeg 7.1.6 codec smoke regressions passed locally. This is not a packaged native decoder test. Full Gradle builds, loader startup and gameplay still require validation. CI matrix covers each loader and version; test menu, pause, HUD, inventory, settings, custom imports and native music before publication.
