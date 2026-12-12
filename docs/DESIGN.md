# Music Toast Enhanced — design

## Scope agreed for the first release

- Extend the existing vanilla music display in the pause menu; do not replace it with a separate player.
- Previous: replay the last actually played background track.
- Play/pause: suspend and resume the same track at its existing playback position.
- Next: stop the current background track and request the next track from vanilla's context-dependent selection, without waiting for the ordinary interval.
- Configurable keybindings for all three actions during gameplay.
- Preserve biome, dimension and situation-based selection, vanilla toast options, and normal transient gameplay notifications.
- Client-only, usable on unmodified servers; no networking or server installation.
- Vanilla-style, pixel-perfect artwork and native button focus/hover behavior; no playlists, custom audio or separate music menus.

## Architecture

Both Fabric and NeoForge are first-class targets starting at Minecraft 1.21.6. Compile the same common sources and assets directly into both loader-specific JARs. Official Mojang mappings are shared; loader-specific entrypoints and keybinding registration stay in their own modules. Fabric API is currently included for client events and keybindings; no Architectury API dependency.

The six approved development phases and version gates are recorded in [ROADMAP.md](ROADMAP.md), which supersedes the earlier implementation order below where they differ.

Technical sequence:
1. Inspect the 1.21.6 pause screen, music notification and music manager mappings.
2. Implement a shared music controller with bounded playback history, tracking actual resolved sounds (not just music-event IDs).
3. Implement scoped pause/resume of the active music channel only. Do not pause other game sounds or use global sound-engine pause. Keep vanilla scheduling from treating intentional pause as track completion; handle world transitions and resource reload.
4. Integrate accessible, localized controls in the vanilla pause-menu music display. Respect GUI scale, notification visibility and long track names. Use native screen input/focus; no clickable overlay while mouse is captured.
5. Register configurable client keybindings for both loaders, test and package.

## Compatibility and ports

Start with 1.21.6, then 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11 and subsequent releases in order. Verify actual mappings, loader availability and runtime behavior per target; do not advertise untested versions. Keep one branch per Minecraft target when differences require it, with both loaders on each branch. The initial main branch targets 1.21.6. Consider multiversion Gradle tooling if branch maintenance grows. Backports below 1.21.6 are deferred because the vanilla UI differs. Test the Fabric build on Quilt; consider Forge later as a separate port.

## Acceptance checks

Both loaders must compile and launch; compare vanilla UI on/off; skip, history and exact pause/resume; no effects on records or other sounds; no track overlap; menu and world transitions; singleplayer/multiplayer; resource reload; keybinding remapping; several GUI scales and languages. Dedicated servers must not require this mod. Phase 3 is in development; no complete release is claimed. See the roadmap for verification status.

## Scope update

The maintainer approved interactive mouse seeking and requested future mod settings in the native Music & Sounds options screen. See ROADMAP.md Phase 4B. Existing saved vanilla toast visibility is respected.

## Settings scope update

The maintainer approved four-corner pause-toast positioning, three size modes, adaptive inventory support and an RGB accent picker. Only position and size are implemented in Phase 5C; see [TOAST_SETTINGS.md](TOAST_SETTINGS.md) for behavior and deferred work. No additional proposed options are approved by this decision.
