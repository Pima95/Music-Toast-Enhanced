# Minecraft 26.4 / 26.4.1 port

Base: corrected 26.3 commit `3325f05693bf94805cbd928d9e09c402e38303a8`.
Mod 1.0.0, Java 25, Gradle 9.8.1 (official distribution checksum),
Fabric Loom 1.19.7, Fabric Loader 0.20.1, ModDevGradle 2.0.151.

| Game | Fabric API | NeoForge |
| --- | --- | --- |
| 26.4 | 0.169.4+26.4 | 26.4.0.34-beta |
| 26.4.1 (default) | 0.170.0+26.4.1 | 26.4.1.4-beta |

One shared branch `mc26.4`, two exact-target builds per loader. NeoForge
is still beta on both targets. No release or version increase.
Reference: [Fabric for Minecraft 26.4](https://fabricmc.net/2026/12/08/264.html).

- Use GuiPipeline.TEXTURED and the new extractor-owned mouse coordinates.
  Migrate screen/widget extraction signatures and injection descriptors.
- Recipe book is a native container widget; use its current bounds and active
  child rectangles (including an open recipe overlay), not removed origin invokers.
- Use vanilla TextureResources / ExternalTextureProvider with explicit release
  of both manager entry and GPU resource. Close NativeImage after upload.
- Sound resolution now returns success/failure, and weighted empty events
  return null. Apply the history/next override only after successful native
  resolution. Keep decoder runtime, archive hashes and security policy unchanged.
- Retain the 26.3 SDL primary-button and pause-control capture fixes.
- Both official manifests still lack patched FreeType natives for Linux ARM64;
  retain the native-only regression path for that platform.

CI builds all four loader/game combinations. The default target is 26.4.1;
use `-Pminecraft_version=26.4` for the older patch. Local checks compile all
shared sources and both loader entrypoints against each official client and
loader API; check declared mixin methods, accessors and invocation targets
against both client bytecodes. These checks do not replace a full Gradle build
or an actual game launch. Verify both loaders in-game, especially hide/show,
previous/next/play/pause, seeking, recipe book, pack icons and color screen.
