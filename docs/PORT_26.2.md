# Minecraft 26.2 port

Base: maintainer-validated 26.1 series commit `283df774470ed8e65c7b59ca9530c2e8cf0c251f`.
Mod 1.0.0, Java 25, Gradle 9.5.1, Fabric Loom 1.17.21, Fabric Loader 0.20.1,
Fabric API 0.161.2+26.2, NeoForge 26.2.0.95 (stable), ModDevGradle 2.0.151.
Existing `mc26.2` branch only; no release.

Migration reference: [Fabric for Minecraft 26.2](https://fabricmc.net/2026/06/15/262.html).
The current screen and screen transitions moved from Minecraft to Gui; the
in-game HUD extraction hook moved from Gui to Hud. The hide-HUD flag is
queried from Hud and the debug overlay from Minecraft. Removed obsolete
touchscreen-specific inventory accessors; carried stacks and quick crafting
still suppress the persistent inventory toast. Rendering uses the Minecraft
GUI extraction API rather than direct OpenGL. The experimental Vulkan
backend still needs in-game validation. Decoder runtime, archive hashes and
security checks remain unchanged.

Local checks: all production Java sources for both loader entrypoints compile
against the official 26.2 client and loader APIs. Static bytecode checks
found all 44 injection/redirect/accessor/invoker method and instruction
targets. Full Gradle builds, loader startup and gameplay still require validation.

Build verification: both loader build jobs and Windows codec tests passed.
Linux ARM64 is not a claimed game target: the official manifest does not
supply an ARM64 Linux FreeType native, and Loom forces LWJGL to Maven Central
when synthesizing ARM64 classifier dependencies. The exact Mojang-patched
FreeType artifact is not hosted there. The ARM64 CI job therefore runs the
same dependency-free production classes, tests, and verified loader resources
without compiling Minecraft-dependent classes. Both loader checks, policy
checks and mandatory isolation checks are preserved; normal builds are unchanged.
