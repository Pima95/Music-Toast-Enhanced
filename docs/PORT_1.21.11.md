# Minecraft 1.21.11 port

Based on the maintainer-tested 1.21.9–1.21.10 port (9618ec4c7deff324d4113c9dd17c09997dc57306).
Mod 1.0.0, Java 21, existing mc1.21.11 branch only.

| Dependency | Pinned version |
|---|---|
| Minecraft | 1.21.11 |
| Gradle | 9.2.1 (SHA-256 pinned) |
| Fabric Loom | 1.14.10 |
| Fabric Loader | 0.18.6 |
| Fabric API | 0.141.7+1.21.11 |
| NeoForge | 21.11.48 |

References: [Fabric 1.21.11 migration](https://fabricmc.net/2025/12/05/12111.html), [NeoForge release notes](https://neoforged.net/news/21.11release/). Versions checked against upstream Maven metadata. Official 1.21.11 client mappings and bytecode were inspected for the music tick/start methods, native toast default, pause render call and sound settings row. The former 1.21.9-only NeoForge workaround is omitted: 21.11.48 upstream uses a mutable filtered mod list.

Adapted renamed Identifier and Util classes, MusicInfo removal (Music and separately queried environment gain), and the native three-state music toast option/default. Native NEVER disables the enhanced panels, PAUSE preserves custom persistent overlays without the vanilla transient notification, PAUSE_AND_TOAST enables both. The local scheduler maintains its stable music context and environmental gain override for selected local music; vanilla gain is otherwise preserved. Audio decoder configuration, archive verification, import security and packaged resources are unchanged.

## Maintainer acceptance

- Launch both loaders, confirm no mixin failures.
- Check settings, all three native toast states, saved preferences, menu, pause, inventory and gameplay overlays, all corners/sizes, color and controls.
- Native-only/selected local WAV/OGG/MP3, shuffle, Previous/Next, seek, mute, pause, silent biome, world change, resource reload, HTTPS import and clean shutdown. Check vanilla environment gain and local playback in a silent biome.
- Open NeoForge Mods screen, search and sort.
- Review both full CI builds and platform isolation/codec checks.

Run `./gradlew :fabric:runClient` or `./gradlew :neoforge:runClient` (Windows: `.\\gradlew.bat`). Keep separate backed-up profiles. Automated checks are not a gameplay test. No public release authorized.

CI compile follow-up: migrated custom AbstractButton subclasses to renderContents, GuiGraphics outline drawing to renderOutline, and SoundInstance event access to getIdentifier (Sound retains getLocation).
