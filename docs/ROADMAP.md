> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Music Toast Enhanced — official development roadmap

Approved on 2026-12-12. Initial target: Minecraft 1.21.6, Java 21, Fabric and NeoForge. Both loaders share common sources and assets; no Architectury. The square icon and extended logo are approved.

| Stage | Target version | Scope | Status |
| --- | --- | --- | --- |
| Foundation | 0.1.0-dev | Multiloader scaffold, first local build, branding | Complete (initial build confirmed by maintainer) |
| 1 | 0.2.0-dev | Music controller, resolved tracks, bounded history, observation logs | Initial implementation validated; both loader CI builds passed and maintainer reports working in-game |
| 2 | 0.3.0-dev | Previous, pause/resume at the same position, next via vanilla context | Initial implementation validated — both loader CI builds passed and maintainer reports working controls |
| 3 | 0.4.0-dev | Native pause-menu toast integration, pixel-art buttons, focus, tooltips | Fixed layout and controls validated by maintainer; Play centering correction pending retest |
| 4 | 0.5.0-dev | Playback progress, stream duration and position, pause synchronization | Read-only progress validated; interactive seeking added at maintainer request, pending validation |
| 5 | 0.5.0-dev | Configurable keybindings on Fabric and NeoForge | Planned |
| 6 | 1.0.0-beta.1 → 1.0.0 | Runtime compatibility, QA, packaging and first stable release | Planned |

## Phase gates

1. **Observation:** record the actual resolved resource selected by vanilla; no duplicate observations per tick; bounded session history; identify starts, changes and ends; do not change playback. Compile and launch both clients and inspect logs for at least two tracks, a transition, a repeated resource, and a resource reload.
2. **Controls:** previous replays a previously observed resource, next preserves vanilla context-dependent selection, pause affects only the active music channel and resumes at the same playback position. Handle music scheduling, reload and world transitions without affecting other sounds.
3. **UI:** extend the existing vanilla pause-menu music display; no independent player. Preserve transient gameplay notifications and visibility settings. Verify long titles, localization, GUI scale, hover, keyboard focus and disabled states. Branding is a visual reference, not a replacement for the vanilla panel.
4. **Progress:** measure actual playback position and duration, including streaming resources, with an explicit unknown-duration fallback. Interactive mouse seeking was added to the approved scope on 2026-12-12.
5. **Bindings:** configurable client keybindings for all three actions, no server requirement. Test remapping and prevent conflicting or repeated actions.
6. **Release:** both loaders compile and launch; verify singleplayer/multiplayer, transitions, reload, sound isolation, no overlap, multiple GUI scales and languages. Tag beta before stable. Port to later Minecraft versions only after the initial target is tested.

Each phase requires both loader builds and runtime checks before it is marked complete. Keep version changes in gradle.properties. Record limitations and test results instead of claiming unverified compatibility.

## Current implementation decisions

- Phase 1 is passive: observe MusicManager.currentMusic after its tick, check the sound engine's active state, and record the selected Sound's identifier and resource path. This is engine-observed activity, not confirmation of audible hardware output.
- Store up to 64 chronological playback entries in memory per client session. A new sound instance is a new entry even if the same resource repeats; repeated observations of the same active instance and resource do not append. No persistent history or world-specific filtering in this phase.
- Phase 1 did not implement playback commands, progress calculation, or UI modifications. Phase 2 starts with next; previous and pause/resume still require actual resolved-resource replay and channel-lifetime validation.
- Phase 1 verification: GitHub Actions run 48992789090 succeeded for both loaders; maintainer reports that the modifications work in game. Specific repeated-resource/reload tests and per-loader runtime results have not been independently documented.

## Phase 2 — initial increment (0.3.0-dev)

- `MusicCommands.next` now checks final music volume and situational music availability, stops only MusicManager background music, then calls vanilla `startPlaying(MusicInfo)` immediately rather than depending on its next tick. Manual Next now prefers less recently selected resources within the same vanilla event (bounded weighted sampling). Natural selection is unchanged. No direct sound engine/global audio actions are used.
- Temporary test shortcut: N or Ctrl+Alt+N on the pause screen, press only (no repeat). Lock-key modifier flags are ignored. Input and dispatch each have separate diagnostics. The original implementation passed CI but failed the maintainer's skip test; the maintainer confirms the revised shortcut skips successfully, but reports repeated selection of three tracks. This is a development aid, not the final configurable keybinding. Remove it when permanent controls are wired.
- Next runtime gates: skip an active song and test an idle interval, test menu/world transitions and zero music volume, confirm records and other sounds are unaffected and no overlaps occur. Exact pause/resume remains unimplemented; Previous is described below.

## Phase 2A — repeat reduction

- Minecraft 1.21.6 has context-specific sound events; the vanilla swamp and underwater events each contain three entries. No global playlist or cross-biome fallback is introduced.
- Manual Next only: keep up to 64 unique event/resource pairs by recency, updated on observed starts/changes and manual resolution. Use the original weighted selection first, then up to 32 additional weighted draws if already recent. Prefer an unseen resource, otherwise the least recent sampled resource. A repeat is still possible with single-track pools or limited sampling. No cached Sound objects survive a command, and ordinary automatic music selection remains unchanged.
- Log the event, initially selected sound and final selection. The new selector has dependency-free regression cases. Both loader CI builds passed (run 48996182039); the maintainer confirms that the repeat-reduction revision works in game.
- CurseForge draft copy is stored in [CURSEFORGE.md](CURSEFORGE.md).

## Phase 2B — Previous

- Previous replays the exact observed sound ID and resource path within the current vanilla music event. It starts at the beginning, not the previous playback position. A separate bounded navigation timeline supports repeated back navigation without appending replays to that timeline; the chronological observation history still records each real playback. Next restores the existing forward timeline first; only new selections branch the timeline.
- While idle, Previous selects the most recent matching history entry; while active, it selects an earlier matching entry. No compatible entry means no action. History is session-local and can contain tracks from different contexts; Previous never overrides the current context.
- Resolve against the live weighted event before stopping the current track. Up to 256 draws may fail to locate a rare or removed resource; in that case keep the current music unchanged. The exact selected Sound is scoped to the synchronous vanilla start call, not cached across commands or resource reloads. No intentionally empty resources are replayed.
- Development shortcut P (or Ctrl+Alt+P) in PauseScreen. N remains Next. Pending replay navigation is committed only when the corresponding instance is observed by the controller. Full compile and in-game validation pending. Pause/resume is the next increment.

## Phase 2C — bidirectional history and pause/resume

- Maintainer confirmed Previous works but requested restoring the original track when moving forward. The bounded 64-entry navigation timeline retains its forward entries after a backward replay. N replays the next compatible historical entry; only at the end of history does N choose a new track. Replays restart from the beginning, not an earlier timestamp. The separate chronological observation log remains bounded to 64 actual plays.
- When an observed managed instance becomes inactive before a vanilla music tick, attempt the next historical entry immediately if the context still matches and the volume permits it. Global audio stop/reload resets the observed instance to suppress false completion. If the historical resource is unavailable, natural vanilla scheduling takes over; manual forward leaves current music unchanged. Engine inactivity is a completion heuristic, not a decoded end-of-stream callback.
- Temporary O shortcut toggles pause on the current music channel via its audio executor. No stop/start or volume muting. A channel-local flag blocks vanilla global unpause for manually paused music and clears on stop/destroy. Vanilla can still end the track on context or device changes. Test in-game persistence, resume position, other sounds, and resource reload before marking the phase complete. No GUI changes.

## Phase 3A — native pause-menu controls

Phase 2 CI run 48999043310 succeeded and the maintainer reports the last implementation works. Detailed edge-case and per-loader gameplay coverage is still not recorded.

- Extend the actual vanilla nine-slice NowPlayingToast sprite by 18 GUI pixels; keep the original song text and music-note icon. Anchor to the real background draw, shift upward only if the bottom would clip, and decline to extend if the resulting panel overlaps a native pause menu widget or would be outside the GUI. No separate player, no transient toast modification.
- Register three native AbstractButton widgets on PauseScreen, draw them only with the vanilla static music panel. Disabled states reflect current compatible history, audio-channel availability, and situational music settings. Play/pause icon reflects the audio executor's acknowledged manual pause state for the exact channel handle. Localized tooltips and native focus/narration. Pixel glyphs are drawn as integer rectangles; approved branding remains unchanged.
- P/O/N temporary shortcuts remain for comparison during initial GUI validation; remove when configurable bindings replace them. The progress bar is not yet rendered. The current controls occupy an 18-pixel extension; a later progress row can be inserted above them.
- Runtime verification pending: actual vanilla sprite interception, screen placement and clicks, Tab/Enter, long titles, visibility setting, GUI scale, language, multiplayer and audio reload. The supported sprite-call variants fail closed to the unmodified vanilla panel if none is reached.

## Phase 3A — visibility correction

Both loader builds for the first GUI revision passed (48999888118), but the maintainer observed an unchanged toast. The previous layout rejected y=0 despite this being a valid vanilla anchor (confirmed in nearby 1.21.8 rendering source; the exact 1.21.6 runtime coordinates still require confirmation). Allow the top boundary, use the actual shadowed vanilla sprite constant, rely on the native pause-screen visibility predicate, and snap unit-scale fractional translations to the GUI pixel grid. Preserve overlap and clipping guards. Log one changed outcome per screen ("Music toast UI: controls attached", or reason for omission); do not log idle frames without a song. Added regression checks for the top-left origin and boundary shift. No audio or branding changes. Runtime validation pending.

## Phase 3A — pause-title collision correction

The follow-up build passed both loaders (49000443842). Maintainer log reports a live creative-music track and `Music toast UI: would overlap native pause-menu widget at 0,40`, confirming sprite interception and identifying the collision guard. Nearby vanilla 1.21.8 PauseScreen source confirms a full-width centered StringWidget title at (0,40); the 1.21.6 runtime diagnostic matches it. Use the actual centered text bounds for the matching native title, including the text shadow, rather than its full-width invisible margins. Keep all other visible widget rectangles protected, including disabled buttons. If a genuine overlap remains, search for the nearest collision-free in-screen panel placement, translating the entire vanilla panel and aligning native control hitboxes; retain vanilla fallback if no space exists. Regression cases cover the false collision, real title/button collision, safe relocation and blocked screens. Audio and branding are unchanged. New build and runtime validation pending.

## Phase 3B / 4A — fixed pause toast and playback progress (0.5.0-dev)

- Both loader builds for the prior revision passed (49001777428), and the maintainer confirms the controls are visible. A native widget retains focus after clicking: mouse hover now controls the fill independently, while keyboard navigation retains a distinct focus outline. All buttons use matching 16x16 hitboxes, 14x14 clipped-corner frames and 8x8 glyph canvases; previous/next are exact mirrors. No branding edits.
- The pause-screen call is explicitly scoped, so the shared static vanilla render method remains unmodified for transient gameplay notifications. The pause-only panel is fixed at 176x62 GUI pixels, with the original 30px header, a 12px progress row and a centered button row. The vanilla nine-slice background, animated note icon, localized title and font are retained. The title is clipped to its viewport, scrolls at 20px/s only on overflow, waits 1.2s at each end and returns to the beginning. A new title resets the animation. The collision-aware placement remains; if no fixed panel fits, use the unmodified vanilla toast rather than obstruct controls. Layout is independent of track name and time strings.
- Duration is read asynchronously from the resolved Ogg Vorbis resource's identification header and end-of-stream granule, with a bounded 16-resource cache per screen and invalidation on global audio reset. Unsupported/chained/malformed or unavailable resources display unknown duration. Position is sampled from the actual OpenAL source on its audio executor (10Hz max per active handle), adding the precise PCM duration of buffers already unqueued by vanilla. Paused source offsets do not advance. This is read-only and does not introduce seeking. Unknown samples show --:--, and no fabricated fill. Exact stream offset behavior and mixin injection points still require runtime verification. Regression cases cover fixed geometry, title scrolling, and synthetic Ogg metadata.
- Test same-size panel for several titles, gameplay notifications, mouse-out after click, keyboard navigation, disabled states, real progress vs known music duration, pause/resume, skip, natural transitions, resource reload and GUI scale. Previous audio commands and history logic remain unchanged.

## Phase 4B — interactive seek and default visibility

- Prior CI run 49004863896 passed for both loaders. Maintainer reports fixed layout, marquee, buttons and playback progress work, except the Play symbol is offset. Move Play one pixel left so its 6x8 painted bounds are centered in the 8x8 glyph canvas; Pause and other controls unchanged.
- Native seek widget within the fixed-size pause panel: hover enlarges the played endpoint into a clipped-corner thumb, thickens the bar and previews the timestamp at the mouse; click or drag and release to commit a single seek. Pointer outside the bar clamps to the ends. Unknown duration/position disables seeking. The right edge targets the final 0.1s (or half of a very short track) rather than an empty stream.
- Static audio uses OpenAL seconds offset. Streaming audio reopens the resolved resource, discards decoded PCM frames off-thread, preserves decoder read-ahead, then replaces queued buffers on the same live channel on the sound executor. Restore the channel's paused/playing state and seed the position counter with the absolute seek time. No new history entry and no new song selection. Cancel superseded work and global audio resets; refuse stale track/channel identities. Stream preparation can take a short time and failure before replacement leaves playback unchanged. Actual AL queue behavior and decoder timing still require runtime tests. No seek in the transient gameplay toast.
- Vanilla Now Playing option starts true for new settings, but an explicitly stored preference still wins on Options.load. Do not force-enable it on every startup. Future mod settings are to be integrated into Minecraft's Music & Sounds screen; define individual controls with the maintainer later. Configurable keybindings remain planned separately.
- Regression checks cover seek coordinate clamping, thumb alignment, duration conversion and unknown-duration fallback. Both loader builds and in-game seek/default tests pending.

## Phase 4C — compatibility and thumb refinement

- Maintainer confirms seeking works; both loader builds for 48ae41e passed (49006670814). Keep the 7x7 thumb silhouette and hitbox; refine its pixel-art bevel and shading only. Other control geometry and seek behavior are unchanged.
- Standard MusicManager music already resolves through the live sound event and resource manager. Add title override/localized/fallback resolution for the enhanced pause toast and document resource-pack/mod coverage and integration tests in CUSTOM_MUSIC.md. Independently managed audio is not automatically supported. No new audio hooks in this increment.
- Log the actual Java runtime and warn if it differs from 21. Maintainer reports two Windows LiveKernelEvent 141 incidents during world entry; supplied log contains an unsupported LWJGL JNI warning and graphics UBO growth, but no direct mod exception or native dump. Root cause unconfirmed. Compare vanilla/Fabric/mod runs on Java 21 before attributing the timeout. No driver or Windows settings changed.
- A conflicting public CurseForge project uses the existing name. The maintainer selected Music Toast Enhanced. See the following phase for migration scope.

## Phase 5A — Music Toast settings and public name

- Approved public name: Music Toast Enhanced; suggested repository name Music-Toast-Enhanced and distribution slug music-toast-enhanced. Rename display metadata, project/artifact names, documentation and key category label. The initial display-name-only migration was superseded by a complete namespace migration. The extended banner still requires a lettering update; README uses the unchanged square icon meanwhile. The repository owner must rename the remote in GitHub Settings; existing clones can update origin without recloning.
- In the native Music & Sounds screen, replace Show Music Toast in its existing row with a Music Toast... button. Preserve the music frequency control and all other vanilla rows. Open a dedicated OptionsSubScreen with the original vanilla visibility toggle and native Done/back navigation. Do not introduce a second preference or override saved values. Save pending sound-slider changes when entering the submenu. Future options will be added here; no additional settings or keybindings in this increment.
- Maintainer confirmed Java 25 was selected during the GPU timeout investigation. Use JDK 21 for the project, Gradle and the launched client. This is a compatibility correction, not proof of the cause of the Windows GPU timeout.
- Test both loaders, menu placement, visibility persistence, language switching, resizing and navigation from main menu and in-game pause. Full build and runtime validation pending.

## Phase 5B — full identity migration and Java 21 daemon

The maintainer requested a distinct mod ID, package names, entrypoints, assets, translations and mixin identifiers. All active project identifiers now use `musictoastenhanced` and `MusicToastEnhanced`. The vanilla visibility preference is unchanged. The project remains independently developed and Apache-2.0 licensed; do not copy code or assets from unrelated projects. The GitHub repository rename is complete. Pin the Gradle daemon to an installed Java 21 JDK while retaining Gradle 8.14.3. Previous commit 5c89120 passed CI; the renamed build requires fresh verification.

## Phase 5C — position and size (0.6.0-dev)

The maintainer validated the Java 21 build and native submenu. Implement four-corner anchoring and three fixed pause-toast sizes. Store client preferences independently of the vanilla visibility toggle. See [TOAST_SETTINGS.md](TOAST_SETTINGS.md) for accepted behavior, deferred inventory adaptation and RGB picker. Inventory and color are not implemented in this increment. Full build and runtime validation pending.

## Phase 5D — adaptive inventory display and RGB accent

Maintainer confirmed all Phase 5C size/position combinations in game. Implement inventory display (default OFF) and persistent RGB accent (default #A9DB96) in the native submenu. The overlay uses real container geometry and item-safe separate mouse capture, preserves stored size, and supports optional modded extra exclusions. The color picker uses native widgets and a live saturation/brightness plane; Done saves, Cancel/Escape discards. The accent changes active outlines, hover tint, progress and seek thumb while preserving default pixels and neutral/disabled states. See TOAST_SETTINGS.md for limits. Both loader and runtime verification pending.

## Phase 5E — polish

Requested refinements: Controls color label, textured swatch, editable synchronized HEX, seven color presets, unchanged default, and explicit inventory overflow hiding with safe gutter and optional modded opt-out. See TOAST_SETTINGS.md. Java 21 build and runtime testing pending.

## Phase 5F — personal colors and music packs UI

Implement persistent personal palette, guarded Save/Delete, opaque prefilled HEX field, and a native Music Packs screen with the Minecraft pack selected by default. Import file/folder actions and actual filtering/selection of playback sources are deferred at the maintainer's explicit request. See TOAST_SETTINGS.md. Both loader and runtime verification pending.

## Phase 5G — idle panel and UI refinement

Maintainer reports the previous functionality works. Keep the enhanced panel visible between tracks; retain native Constant frequency rather than duplicating it. Rework Music Packs into resource-pack-style native available/selected lists and remove gray backing rectangles from the personal and preset swatches. Import and playback integration remain explicitly deferred. Both loader and runtime verification pending.

## Phase 5H — inventory notification collision, pack polish and selection gating

Maintainer reports the prior tests passed except for the duplicate transient music notification in inventories, untranslated list headers, missing arrow sprites, and inactive pack selection. Suppress only the temporary music notification while the persistent inventory panel is visible; leave other notifications and hidden-panel fallback alone. Use native transferable_list arrows and pack title translations. Keep selected-only order arrows inactive for the single entry. Minecraft selection now gates all new MusicManager starts, including history navigation, regardless of frequency; let an already playing track continue normally. Re-enable restores vanilla scheduling. No file/folder import or custom sources. CI and runtime checks pending.

## Phase 6A — local track discovery and pack selection

Use the active game directory's `tracks` subdirectory (normally `.minecraft/tracks`), created automatically on the first music tick. Direct OGG files are single selectable entries, normal folders containing direct OGG files are packs. ZIP archives, nested folders, other formats and symbolic links are not supported in this increment. The catalog checks names/extensions, not audio decoding. Add Open tracks folder and Refresh actions and persist selection/order independently of the rest of the preferences. Missing selected items retain their identity and can be removed. This phase deliberately does not register audio resources or play local files; Minecraft gating from 5H remains unchanged. Next phase integrates local Ogg streams with native scheduling, history, progress and seek without modifying resource packs. Both loader and runtime verification pending.

## Phase 6B — expanded media catalog and ZIP pack art

Recognize OGG/OGA/Opus, WAV, MP3, MP4/MOV, M4A/AAC, FLAC, AIFF, WMA, WebM/MKA in the local catalog. These are discovery formats only; codec decoding and native playback are not yet integrated. MP4/MOV are containers and future playback must extract their audio stream, not show video. ZIP packs support safe nested entries, direct streaming reads without extraction, deterministic track ordering, and persistent selection IDs. Use the first PNG/JPG/JPEG/BMP/GIF whose basename contains `item` (case insensitive), preferring root images. Normal folders support the same icon convention. Decode bounded images to 32×32 preserving aspect and transparency, with default icon on error; release GPU textures when closing or refreshing. Invalid ZIPs are skipped. No original files modified. CI and GUI verification pending.

## Phase 6C — native local playback

The 6B build passed but catalog-only entries were not playable. Integrate selected local tracks into MusicManager's native scheduling and SoundBufferLibrary streaming, including local-only contexts in silent biomes; retain the current local context until the track ends. Alternate native and personal tracks when both sources are enabled, cycle personal tracks in selected pack order, skip deselected tracks in history, and preserve native frequency. Prepare media off-thread; direct Vorbis and Java Sound PCM, optional FFmpeg on PATH for other codecs (first audio stream, no video, temporary bounded WAV, no original modification). Local title, duration, pause and seek use existing native channel infrastructure. Clear mouse focus after Open tracks folder and Refresh. Build and runtime verification pending.

## Phase 6D — notification names, MOV diagnostics and GPU isolation

Use the same resolved track title for enhanced and vanilla scrolling notifications (including width). Optional UTF-8 tracks.properties at the pack root maps title.<exact relative filename> to a display title, with filename fallback. FFmpeg uses CPU only and logs bounded decoder errors, checks the explicit JVM executable override and Windows WinGet link before PATH. Add diagnostic -Dmusictoastenhanced.disablePackIcons=true and limit simultaneous custom pack textures to 128. LiveKernelEvent 141 is a Windows graphics-engine timeout; source inspection alone cannot establish or exclude a mod trigger. A/B test with no mod, then mod with local audio off, then icons disabled and local audio on. CI/runtime verification pending.

## Phase 6E — single-file playlist and MOV conversion

Unify ordered selected sources for root singles, folders and ZIPs. Publish the entire prepared queue atomically rather than exposing partial prefixes during conversions; report per-pack preparation and failure status. Convert unsupported formats (including MOV) to native Ogg Vorbis rather than temporary WAV using CPU-only FFmpeg with libvorbis. Search the explicit override, portable game directory tools/ffmpeg(.exe), WinGet link/package and PATH. FFmpeg is still external; a missing decoder or missing audio stream remains an actionable error, not a successful import. Add selected-root MOV and mixed-source regression checks. Runtime playback verification pending.

## Phase 6F — explicit FFmpeg setup and error visibility

Separate the converter from Minecraft to test real encoded fixtures. Resolve a trusted explicit executable, instance tools folder, WinGet or absolute PATH entries; report absence clearly. Add user-initiated WinGet/portable setup script, Open logs and per-pack decoder errors. Local audio isolation JVM switch for crash diagnosis. External FFmpeg still required for non-native codecs. No crash root-cause claim without debugger and client logs.

## Phase 6G — instance-specific decoder setup

User's runtime log confirms FFmpeg is not found, while local OGG preparation and playback succeed. Add explicit loader-specific setupFfmpeg Gradle tasks, manual executable override, and real Windows fixture conversion checks before reporting installation success. No changes to native audio scheduling, rendering or format selection. No silent downloads or installation on game launch. Verify on the user's Windows machine.

## Phase 6H — portable desktop decoder and UI polish

Local MP3/MP4/MOV playback validated with external FFmpeg. Package pinned upstream LGPL native archives as opaque resources for Windows x64, Linux x64/arm64 and macOS x64/arm64. Extract the selected CLI and shared libraries to private session temp storage on demand. Convert with CPU-only native Vorbis encoder. No first-run network download or system installation. Explicit external override remains. Bundled-only fixture test runs from Gradle check; clean-machine in-game tests and decoder license/source distribution review are release gates. Hide enhanced and scrolling toast at effective MUSIC volume zero. Remove Open logs and its translations, retain normal logging and failure tooltip. Next design phase: import music via authorized direct links, not yet implemented.

## Phase 6I — shuffle and compact note headers

The maintainer reports bundled playback and the mute/menu changes working. Shuffle all playable selected personal tracks (root files, folder tracks and archive tracks) without replacement during a cycle; do not immediately repeat a track across cycles if alternatives exist. Only actual starts consume tracks. Historical Previous/Forward remains exact, vanilla/local alternation unchanged; list ordering remains a catalog preference, not the personal playback sequence. Reuse the animated note sprite and idle gray in every effective toast size; small hides both title and notes when hovered. No external media mod dependencies: maintain the bundled decoder. Link import is the next design task, not implemented in this phase.

## Phase 6J — playback mode and URL UI prototype

Add persisted Shuffle toggle in toast settings, default On for existing installations. On retains random local cycle and native alternation; Off follows selected pack order, including a single Minecraft slot if enabled, and stable alphabetical entry order within folders/ZIPs. Current playback/history remain intact, reordering affects the next new selection. Add native editable URL field and adjacent disabled Add button below Available; no import, requests, remote metadata, saved URL or playback until backend design is approved. No other multimedia mod dependencies.

## Phase 6K — settings arrangement, native scrollbar geometry and URL design

Place Inventory and Shuffle on the same row, Color and Music Packs on the next. Match the vanilla TransferableSelectionList approach by overriding scrollBarX for each narrow list and reserving row gutters. Keep native scrollbar rendering, mouse drag and wheel handling; preserve separate scroll positions after transfer/reorder/refresh. Proposed online source: YouTube single video and playlist links, with disc and jukebox icons respectively. Metadata enumeration is distinct from playback authorization; do not implement audio extraction or a hidden background YouTube player. Spotify excluded. See URL_IMPORT_DESIGN.md. No network backend added in this phase.

## Phase 6L — automatic playback eligibility

Frequent remains Minecraft's native frequency (up to ten minutes between songs); do not force Constant. Fix native-slot eligibility in mixed local/native selections: check actual situational music, positive context gain and a nonempty native event before choosing native; otherwise use the ready local catalog, including in ordered mode and history filtering. Wake the idle native scheduler when local preparation becomes ready, when entering a world with ready tracks, or on restoring audible music volume. Do not repeatedly reset normal gaps or interrupt a current song. The reported idle session has no runtime log; the fixed edge cases are plausible causes, not a confirmed reproduction. URL design remains separate.

## Phase 7A — explicit direct-media import and local media hardening

Implement HTTPS file and static M3U/M3U8 import with offline conversion and new disabled catalog entries. No YouTube extraction, Spotify, HLS or live radio yet. Read vanilla pack.png for the Minecraft icon. Apply bounded explicit-format conversion to all local files and archives, cap catalog entries and cached media, and add URL policy regressions. Security review and real network/platform tests remain release gates.

## Phase 7D — linked item management

Pixel chain badge and linked track/playlist description, native Delete import button in the right footer row, selection from either list, confirmation, bounded local removal and saved-selection cleanup. Existing MTE imports recognized by generated naming convention. User confirmed 7C playback works; correct codec regression to exercise the known Vorbis assertion and PCM recovery.

## Phase 8–11 — feature freeze and release hold (maintainer decision)

No public release until ALL phases 8 (security), 9 (stabilization), 10 (release preparation) and 11 (ports and per-target validation) are completed, with explicit maintainer approval. Keep 0.6.0-dev and private development artifacts. See RELEASE_GATES.md and SECURITY_AUDIT.md. No new feature scope. Phase 8A adds registered import integrity, offline parser robustness checks and bounded decoder diagnostic pipes; verification pending.
