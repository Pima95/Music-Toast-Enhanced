# Minecraft 26.3 port

Base: maintainer-validated 26.2 commit `d2fda77aaf23d969ca502f69dc50ad25a0c6e70b`.
Mod 1.0.0, Java 25, Gradle 9.6.1 (official distribution and wrapper SHA-256 verified),
Fabric Loom 1.17.21, Fabric Loader 0.20.1, Fabric API 0.170.0+26.3,
NeoForge 26.3.0.119 (stable), ModDevGradle 2.0.151.
Existing `mc26.3` branch only; no release.

Migration reference: [Fabric for Minecraft 26.3](https://fabricmc.net/2026/09/15/263.html).
Minecraft now uses SDL input; use native InputConstants scancodes and
left/right modifier masks instead of GLFW. Native folder opening now uses
Blaze3D.openPath, as in the vanilla pack selection screen. Read the original
vanilla pack icon via Pack.openMetadata, closing metadata and input stream.
The sound-instance resolution hook is now getOrResolve; weighted sound
selection remains scoped to explicit music commands. NeoForge retains
iconFile metadata. Decoder runtime and archive hashes remain unchanged.

Linux ARM64 still has no official patched FreeType native in the 26.3
manifest. Preserve the 26.2 native-only test configuration for that CI
runner, without claiming ARM64 gameplay compatibility. Other builds
compile both full loader variants.

Local check: both loader entrypoints and common code compile against the
official 26.3 client and loader APIs. Full Gradle builds and live gameplay
require separate validation, especially pause-screen shortcuts, next/previous
selection, local imports, music pack icon and inventory interactions.
