# Development setup

Install JDK 21. The included Gradle Wrapper pins Gradle 8.14.3. From the repository root:

```powershell
.\gradlew.bat clean build
.\gradlew.bat :fabric:runClient
.\gradlew.bat :neoforge:runClient
```

On Linux/macOS, substitute `./gradlew` for `.\gradlew.bat`.

The individual builds are `:fabric:build` and `:neoforge:build`; artifacts are in each module's `build/libs`. Import the root Gradle project in IntelliJ IDEA.

The default Minecraft target is 1.21.9. Select 1.21.10 by appending `"-Pminecraft_version=1.21.10"` to any Gradle command. Both loader dependency versions are selected from the pinned target table in `build.gradle`. The common directory is a shared source set, not a standalone JAR.

```powershell
.\gradlew.bat clean build "-Pminecraft_version=1.21.9"
.\gradlew.bat :fabric:runClient "-Pminecraft_version=1.21.9"
.\gradlew.bat :neoforge:runClient "-Pminecraft_version=1.21.9"
.\gradlew.bat clean build "-Pminecraft_version=1.21.10"
.\gradlew.bat :fabric:runClient "-Pminecraft_version=1.21.10"
.\gradlew.bat :neoforge:runClient "-Pminecraft_version=1.21.10"
```

Keep test worlds backed up and use separate game profiles; the development run directories are shared across targets. Copy the build artifacts before running another clean build. See [port validation](PORT_1.21.9-1.21.10.md).

## Phase 1 smoke test

The regular build runs dependency-free controller regression checks for each loader. To run them directly:

```powershell
.\gradlew.bat :fabric:musicHistoryTest :neoforge:musicHistoryTest
```

Launch either client with the commands above. Keep music volume above zero, wait for a background track, and inspect the console or the respective module's `run/logs/latest.log` for `Music STARTED`, `Music CHANGED`, and `Music ENDED`. Repeat after joining a world, returning to the menu, and reloading resources. Entries report the event, selected sound identifier and actual resource path. Idle periods and repeated ticks should not spam logs. Observe normal vanilla music and notifications; this build adds no buttons or audio actions. A music engine active state does not guarantee audible playback.

The NeoForge 1.21.9 dependency is a beta; 1.21.10 uses a stable dependency. The project is licensed under Apache-2.0. Both loader metadata files use the shared mod_license property, and binary and source JARs include the root LICENSE.

## Phase 2A smoke test — Next

1. Build and launch either client using Java 21.
2. Enter a world, enable music and wait until a track plays.
3. Open the pause menu and press **N** once (Ctrl+Alt+N is still accepted). The console should show `Music NEXT key detected`, `Music NEXT requested`, and `Music NEXT dispatched`, then an observed STARTED or CHANGED transition if a new sound becomes active. If the key log is absent, the input path has not fired. If dispatch is present but no new track becomes active, report the surrounding audio logs. A new `Music NEXT selected` line reports the actual event, final selection and original weighted draw. Manual Next prefers unseen or least recent sampled resources; a single-track pool or bounded sampling can still repeat.
4. Check that the ordinary interval is skipped, only background music is stopped, and other sounds (including jukebox records) are unaffected. Repeat during an idle music interval, after a world transition, and with music set to zero (respect vanilla settings).
5. Hold the shortcut briefly to verify no repeated skip requests, and check that it does not run outside PauseScreen.

This temporary shortcut will be replaced by native toast controls and configurable bindings. Pause/resume and the progress bar are not part of Phase 2A; Previous is described below. The original 0.3.0-dev build passed both loader CI jobs, but the maintainer reported that the shortcut did not skip. The maintainer confirms that the revised shortcut skips successfully, but reports three recurring songs. The repeat-reduction revision passed both loader CI builds and the maintainer's runtime test. Test repeated N presses in one biome and after changing biome, checking the event and sound fields. Natural transitions should remain vanilla.

## Phase 2B smoke test — Previous

1. In one biome, listen to A, press N to play B, then N again to play C. Wait for each Music STARTED/CHANGED observation.
2. In the pause menu press P (or Ctrl+Alt+P). Confirm B restarts from the beginning, then press P again after observation to confirm A. Compare exact sound IDs in logs.
3. At the oldest entry P should do nothing. N after going back restores the next historical track; new selection occurs at the end of history.
4. Check P with empty history, during idle music, after changing biomes, after resource reload, and with music volume zero. An unavailable historical resource or incompatible context must leave current music unchanged. Other sounds and records must be unaffected.
5. Logs: Music PREVIOUS key detected, Music PREVIOUS selected, Music PREVIOUS dispatched, then the observed transition. An ignored command logs the reason when no compatible entry or exact resource is found.

The P shortcut is temporary and restricted to PauseScreen. The new implementation has regression cases in musicHistoryTest; full loader build and gameplay validation are pending.

## Phase 2C smoke test — forward and pause

- Play A, B, C using N. P then N must restore C exactly; P twice then N twice must restore B then C. After P, allow the track to finish naturally; the next compatible historical track should restart automatically. Check Music FORWARD or Music AUTO_FORWARD dispatched in the log. At the end of history N uses the prior anti-repeat logic.
- Press O in PauseScreen during active music. Confirm Music PAUSED, close the menu and verify music remains paused while other sounds work. Open the menu and press O again; confirm Music RESUMED and that the song continues at its prior position. Try N/P while paused, no active music, resource reload and biome transitions. Do not expect pause to survive a destroyed channel.
- All three shortcuts are temporary; no toast UI yet. CI and runtime validation of this increment remain pending.

## Phase 3A smoke test — native controls (0.4.0-dev)

1. Build with Java 21 and launch either client. Enable the vanilla Now Playing toast. While a track plays, open the real pause menu; the existing panel should grow by 18 GUI pixels and contain Previous, Pause/Play and Next beneath the original title and icon.
2. Click Next, Previous, then Next and verify the same historical song returns. Click Pause, confirm the icon becomes Play, close the menu and verify only music remains paused. Resume with Play. Check disabled Previous at the oldest compatible history entry and tooltip translations.
3. Try Tab and Enter/Space, different GUI scales and window sizes, long names, Italian and English, and toggling vanilla toast visibility. If there is no safe room the original panel should remain unmodified. Gameplay transient toast must be unchanged. P/O/N are retained as development fallbacks during this increment.
4. The first GUI revision compiled for both loaders but was invisible in the maintainer test. The follow-up allows the vanilla top-left anchor and logs each changed outcome. While a track is active, look for `Music toast UI: controls attached` or the explicit reason for omission. If no controls appear, provide the relevant line from `run/logs/latest.log` and the loader. No progress bar in this increment. No progress bar in this increment.

### Pause-title collision follow-up

If the log previously reported a widget at (0,40), rebuild with the title-bound correction. Open the pause menu during music, confirm `Music toast UI: controls attached: toast=(...)`, and click the three controls. Check that the centered pause title and all native menu buttons remain visible, including with long song titles and a smaller window. The extended toast may move only when it would actually overlap visible content; if no free slot exists, the log reports `no collision-free location` and vanilla remains unchanged.

## Phase 3B / 4A smoke test — fixed layout and progress (0.5.0-dev)

- While a song plays, open the pause menu and click the three native buttons. After moving the mouse away, the hover fill must disappear. Tab focus should remain accessible without a persistent mouse highlight. All glyphs must stay inside their matching frames.
- Skip between short and long titles. The 176x62 pause toast must remain the same size, with only overflowing text scrolling. The transient gameplay toast must still use vanilla width and have no controls/progress. Small GUIs without a free fixed-size slot fall back to vanilla.
- Compare displayed duration with the actual audio, verify elapsed time increases, pauses with O or the pause button, resumes at the same point, and resets for the next track. Check streaming tracks after multiple buffers are recycled (no repeated jumps to zero). Test resource reload and no-track state. Unknown duration/position is displayed as --:-- instead of a guessed value.
- Initial metadata and OpenAL integration requires full loader compilation and in-game validation; no seek interaction is implemented.

## Phase 4B smoke test — interactive seeking and default visibility

- Test Play centering in the green frame. Hover over the progress bar and verify the thicker bar, thumb and timestamp preview. Click near the middle, drag back to the start, drag outside both edges and release. Verify audible position, time and progress all agree; the selected song and 64-entry history must be unchanged. Test while paused, resume, seek repeatedly, skip while a seek is preparing, reload resources and change sound devices. Watch for Music SEEK applied or preparation/queue errors in the log. Unknown duration disables seeking. The extreme right targets a tiny playable tail, then natural completion.
- Test a fresh isolated game directory with no options.txt: Now Playing should default to enabled. Turn it off in Music & Sounds, restart and verify it remains off. Existing explicitly saved false is preserved. Do not delete the user's actual settings to test.
- No new sound-menu configuration widgets in this increment; they are planned for the next settings work. No changes to the transient vanilla notification layout.

## Phase 4C — compatibility and Windows GPU timeout triage

See CUSTOM_MUSIC.md for resource-pack and mod testing. The thumb remains 7x7, with revised shading. Both loader builds of the prior seek revision succeeded, and the maintainer reports seeking works.

For Minecraft 1.21.6 use JDK 21, including the actual launched game process. Check java -version, gradlew --version, and the mod initialization line (now includes actual runtime). Use gradlew :fabric:runClient --info to inspect the executable. If a newer JDK is used, set JAVA_HOME and PATH to a real JDK 21 installation, stop Gradle daemons and retest. Compare a clean vanilla 1.21.6 profile, Fabric with Fabric API only, and the mod, with the same Java, settings and a copy of the test world. Windows LiveKernelEvent 141 indicates a graphics engine timeout, not a diagnosis of the mod; inspect Reliability Monitor and WATCHDOG live dumps if available. Do not modify TDR timeouts as a first step. No cause established from the supplied excerpt.

## Music Toast settings and repository rename

Open Options → Music & Sounds. Music Toast... replaces the original visibility toggle beside the music frequency setting. Open it, toggle the original Show Music Toast option, return using Done or Escape, then reopen and restart to verify persistence. Check music frequency and pending volume-slider changes are preserved. No new config file is introduced.

After the owner renames the GitHub repository to Music-Toast-Enhanced, update an existing local clone using `git remote set-url origin https://github.com/Pima95/Music-Toast-Enhanced.git`, then `git remote -v` and `git pull`. No reclone or local folder rename is required. Until the owner completes the rename the original remote remains valid. The internal mod ID is now musictoastenhanced. Remove old development JARs before launching. On clean builds the JAR basename is music-toast-enhanced; do not keep both the old and new JAR in the mods folder.

Use Java 21 for the IntelliJ project SDK, Gradle JVM and game launch configuration; check the runtime initialization log. Java 25 can remain installed for other projects.

## Gradle daemon JDK

`Unsupported class file major version 69` means Java 25 bytecode. Gradle 8.14.3 cannot run on Java 25. `gradle/gradle-daemon-jvm.properties` pins the daemon to a locally installed JDK 21, without hard-coding a machine-specific path. Set JAVA_HOME to the actual JDK 21 directory and prepend its bin directory to PATH for the current shell, stop the old daemon, and run `gradlew --version` before building. IntelliJ's Gradle JVM must also use JDK 21. Keep Java 25 installed for other projects. If no JDK 21 is detected, install it or set JAVA_HOME; the project does not automatically download a JDK.

## Phase 5C smoke test — toast preferences

Open Options → Music & Sounds → Music Toast. Cycle Position and Size, return to the pause screen during music and check every combination. Large keeps its existing 176×62 design and interactive timeline. Medium is 150×46, with title and three buttons. Small is 120×30; hover anywhere inside it to replace the title with three buttons, move out to restore the title. No layout resize on hover. Check that the buttons click only when shown and the seek bar cannot be used in Medium/Small. Check long titles, resizing, real widget overlaps, and that transient gameplay notifications remain vanilla. Restart the game to verify the two new settings persist in config/musictoastenhanced.properties (defaults TOP_LEFT/LARGE when absent or invalid). The chosen corner is preferred; if it overlaps visible native content, the existing collision solver relocates the panel without changing the saved preference or chosen size; if no safe placement exists, retain vanilla. Inventory support and RGB are deferred. Java 21, both loaders.

## Phase 5D smoke test

Enable Inventory Toast in Music Toast settings, open survival and creative inventories, chest, large chest, furnace, crafting table and modded containers. Check all corners, smaller GUI windows, recipe book opened/closed, effect panels, item pickup, quick craft, drag, drop, double-click and music clicks/seeking. No inventory slot operation should follow a captured music gesture. The overlay hides while holding an item and when no safe slot exists; saved size remains unchanged. Test a modded overlay separately: custom-drawn regions need explicit exclusion integration if not exposed as slots or widgets. In Color, use the plane and hue/RGB sliders, reset and save/cancel, restart and verify persistence. Verify exact default color and the same accent in pause/inventory. No changes to the transient vanilla notification or audio/history.

## Phase 5E test

Try entering #C03FA9 and bare C03FA9 into the native HEX field, lower-case, Ctrl+A/paste, partial values (Done must disable), and switching between sliders, plane and preset buttons; all controls and preview should synchronize. Reset must give #A9DB96; Cancel/Escape should not save. Open inventories that nearly fill the screen (increase GUI scale or resize) and verify that the overlay disappears if even Small has no safe location, then returns automatically when enough room exists. Test full-screen opt-out for modded screens separately. Check previous pause behavior unchanged.

## Phase 5F smoke test

Open Controls color and confirm the current applied color is visible in the HEX field. Enter a new color, Save, select another color, then select the saved swatch and Delete. Save must reject built-ins and duplicates; Delete must be disabled for presets/default and unsaved or invalid values. Add enough colors to paginate; verify restart persistence and that saving/removing favorites does not apply the current accent until Done. Cancel should retain explicit palette actions but discard an uncommitted applied color. Open Music Packs, confirm Minecraft ON by default, toggle and save, reopen and restart; Cancel should discard a pending toggle. Add songs/folder are disabled for now, and actual playback must remain unchanged in this GUI-only increment.

## Phase 5G smoke test

With Default/Frequent frequency, wait for a song to finish; check the pause toast and enabled inventory toast remain visible with the idle label, disabled seeking and available Next. Test all sizes, corners, hover, music volume zero, disabled toast, crowded inventories and new world entry. Constant is the native continuous frequency; verify a natural transition. In Music Packs move Minecraft between Available and Selected by mouse and keyboard, verify Done persists and Cancel/Escape discards, and confirm audio is unchanged. Check swatches, selection/focus, pagination, resize and Save/Delete at several GUI scales. No imports are active.

## Phase 5H smoke test

With an inventory panel visible, click Next/Previous repeatedly: only the persistent panel should render, including at the top-right corner. Close inventory or make the panel unable to fit and verify ordinary notifications still work; achievements and recipe toasts remain unchanged. Check Available/Selected headings in English/Italian, hover the record icon, click transfer arrows and verify the two reorder areas do not move the single pack. Deselect Minecraft and press Done during a track: it must continue normally, but Next/Previous must disable and no new song may start at natural end, context change or under Constant frequency. Pause/seek remain available for the current song. Repeat when already idle and after restart, test Cancel and re-enable, and confirm jukeboxes/effects unchanged. Import remains disabled.

## Phase 6A smoke test

Start the client and confirm `tracks` exists in the active game directory. Open Music Packs, use Open tracks folder, add one OGG at the root and a folder with two OGG files, then Refresh. Verify names, counts, transfer arrows, order, Done/Cancel and restart persistence. Ignore empty folders, MP3 and nested subfolders. Rename/remove a selected folder and refresh; its missing entry should remain removable. Local entries are catalog-only and must not start audio yet. Regression tests exercise temporary directories and preference round trips.

## Phase 6B smoke test

Place WAV/MP3/MP4/MOV/FLAC files and a ZIP with nested audio and `my_item.png` in tracks; Refresh. Check individual entries, ZIP track count, custom icon, hover arrows, order, Done/Cancel and restart. Try invalid ZIP/image, missing logo, upper-case extensions and remove/re-add ZIP. No playback yet. Catalog regression checks include ZIP member stream reading, path traversal rejection, icon scaling, and format recognition.

## Phase 6C smoke test

Select only a WAV and OGG, Done, open pause and click Next; wait for Local music prepared/ready logs. Confirm title, duration, pause/resume, seek, previous/next, natural end and silent biome playback. Test mixed Minecraft/local and remove an active pack; the current song should finish and no deselected track should be chosen. Install FFmpeg on PATH for MP3/MP4/MOV/FLAC where Java Sound cannot decode them. Test ZIP tracks, invalid media and resource reload. Check folder and refresh buttons lose white focus border after mouse-out while keyboard navigation still works. CI is not runtime validation.

## Phase 6D smoke test

Check scrolling notification and enhanced toast show the same readable names for local and vanilla tracks. ZIP with tracks.properties: title.<exact relative entry>=display title; use UTF-8 and Java properties escaping. Verify filename fallback. Try audio-bearing MOV with FFmpeg on PATH or -Dmusictoastenhanced.ffmpeg=C:/path/ffmpeg.exe; check logs for missing executable or no audio stream. Compare GPU timeout behavior with and without mod and with -Dmusictoastenhanced.disablePackIcons=true. Record latest.log, driver version and WATCHDOG dump if reproduced. No diagnosis of hardware from CI alone.

## Phase 6E smoke test

Select a root-level OGG only, then root WAV only; confirm natural start and Next. Select a root MOV and a ZIP MOV together with an OGG folder. Confirm each selected source is counted and plays; inspect per-pack status and latest.log for decoder errors. FFmpeg with libvorbis is required for MOV; place a trusted portable executable in tools/ffmpeg.exe under the active game directory or install on PATH. The converted temporary OGG is opened by the same native decoder as Minecraft music. Verify no audio stream produces a visible failure count rather than blocking the other entries.

## Phase 6F — decoder setup and actual-media smoke checks

On Windows run `powershell -File .\\tools\\Install-FFmpeg.ps1 -GameDirectory .\\fabric\\run` (or `neoforge\\run`, or the actual launcher instance). This explicitly installs Gyan.FFmpeg via WinGet if needed and copies a tested executable to the instance's tools folder. No install or download is initiated by the game. Restart or press Done to reprepare. Music Packs now has Open logs and a failure tooltip on the text of selected entries. Send the actual instance's logs/latest.log, not only Windows sysdata. `bash tools/test-codecs.sh` uses Java 21 and FFmpeg on PATH to generate and convert real MP3, MP4, MOV and ZIP MOV, checking output Vorbis duration. For graphics timeout A/B diagnosis use Java 21 and `-Dmusictoastenhanced.disableLocalAudio=true -Dmusictoastenhanced.disablePackIcons=true` or remove the mod; these are isolation switches, not a proven TDR fix.

## Phase 6G — confirmed missing decoder on Windows

A Fabric development log confirmed that the local catalog and OGG playback work, but MP3/MOV entries are skipped because FFmpeg is not found in the actual game directory or PATH. This is a dependency setup failure, not a biome or pack selection bug. From the repository root on Windows run:

```powershell
.\gradlew.bat :fabric:setupFfmpeg
# or
.\gradlew.bat :neoforge:setupFfmpeg
```

This explicit task invokes Install-FFmpeg.ps1 for the correct loader's run directory. It does not run automatically during build or runClient. It prints the exact required path, uses the existing portable decoder or WinGet, then tests genuine MP3, MP4 and MOV fixtures converted to Vorbis using the same options as the mod and verifies decoding of the output. If FFmpeg is installed elsewhere, pass `"-PffmpegPath=C:\path\to\ffmpeg.exe"`. For a custom launcher instance invoke the script directly with -GameDirectory. A successful setup must report PASS for all three formats and the final executable path. Press Done in Music Packs or restart the client. If a failed entry persists, inspect the new decoder error in latest.log rather than changing the playback scheduler again. This does not bundle FFmpeg or prove in-game playback; Windows setup still needs a local test.

## Phase 6H — packaged decoder verification

Run `./gradlew :fabric:bundledCodecTest :neoforge:bundledCodecTest`. This explicitly refuses external FFmpeg and verifies real MP3, AAC MP4, AAC MOV and ZIP MOV conversion and duration. Build checks run this test on supported hosts. The standalone shell test remains an external decoder test. Test final JAR in a fresh game instance without external FFmpeg: root MP3 and ZIP MOV, play/seek/next. Verify music and master mute, unmute, pause and inventory including vanilla notifications. Confirm only Open tracks folder and Refresh appear. Manual setup is a developer fallback. Public release requires DECODER_LICENSES.md review and corresponding source distribution.

### Packaged decoder platform checks

The corrected MP3 fixture passed Base64 and SHA-256 validation in CI, but the Linux decoder process could not start because the runner lacked libpulse.so.0. Linux build jobs install the ordinary audio/graphics shared libraries required by the upstream binary, not a system FFmpeg executable. A separate Windows job runs both loaders' bundled-only codec tests without installing FFmpeg. The Linux native archives are dynamically linked and require compatible OS runtime libraries; they are not fully static standalone binaries. Clean-machine playback and remaining platform checks are still release gates.

## Phase 6I smoke test

Select a folder with at least four distinct tracks and disable Minecraft temporarily. Press Next through a full cycle and verify every track plays once before repeating, including the cycle boundary; repeat using selected ZIP and standalone tracks, then test Previous/Forward and Minecraft alternation. Refresh an unchanged selection and confirm no forced restart. Test medium/small in pause and inventory with a long title: note animation, gray idle note, no overlapping controls, and small hover hides/restores both note and title. Verify mute still hides all toast types. The next design phase is URL import.

## Phase 6J smoke test

Switch Shuffle off, move a folder, a standalone track and Minecraft in Selected, Done, then use Next at the history tip: verify current track continues and new selections follow the updated order. Switch Shuffle on and verify random cycles. Restart and confirm saved mode and other settings persist. In Music Packs type/paste a URL, resize, refresh and check that the left footer row does not overlap list entries or existing buttons. Add is disabled; no network or disk import should happen. Verify English/Italian labels and keyboard focus.

## Phase 6K smoke test

Fill both Music Packs columns with more entries than fit on screen. Check the scrollbar at each column's right edge, drag each thumb with the left mouse button, release outside the column, wheel-scroll each list independently, transfer/reorder entries and refresh. Check short lists hide the scrollbar and resized windows keep the hit area aligned. Confirm Inventory/Shuffle are adjacent. URL Add remains disabled; no network request. See URL_IMPORT_DESIGN.md for the proposed link scope.

## Phase 6L smoke test

In a world, select a playable local file or folder, set audible music/master sliders, and choose Constant to test automatic starts (native delay about five seconds after completion). Repeat with Frequent, allowing its native interval of up to ten minutes. Enter a world with an already-ready local catalog and no active song; mute/unmute while idle; select both Minecraft and local tracks in a silent biome with Shuffle on and off. Verify no forced vanilla start in an unavailable native context, no repeated timer resets and no interruption of a current track. Check latest.log for Local music library ready, Local music skipped, Music STARTED/ENDED; if idle persists provide that log and elapsed in-world time. Test native-only playback separately.

## Phase 7A smoke test

Try the authorized direct OGG examples in SECURITY_MEDIA.md through Add. Imported files appear in Available; select and Done, then verify restart/offline playback and Shuffle/history. Try a static M3U playlist with absolute HTTPS media URLs. Test invalid HTTP, local paths and private destinations; no download or partial imported track should appear. Verify existing OGG/WAV/MP3/MP4/MOV and ZIP playback with bundledCodecTest, malformed files rejected, and vanilla icon. Do not use untrusted real media as a security test. Check CI before release.

## Phase 7B smoke test

Paste a direct HTTPS OGG URL, press Add, move the pointer away and verify Add no longer retains keyboard focus. On failure check the new category in the screen and latest.log (HTTP status, network, TLS, DNS, timeout, decoder, storage or invalid content). No full URL or query is logged. Retry the Wikimedia examples. All three 7A CI jobs passed; real live import still needs in-game validation.

## Phase 7C

Reported: imported C_melodic is present but Playable 0/1. Container-duration checks alone did not exercise the Minecraft Vorbis reader. Retry rejected normalized Vorbis through bounded FFmpeg PCM conversion, verify actual PCM format/data and preserve the original source. No need to re-download already imported tracks. CodecSmokeTest now checks the saved imported OGG second conversion and PCM fallback on the packaged decoder. The exact runtime failure remains unconfirmed without latest.log; in-game playback still needs testing. Original vanilla pack.png now uploads unmodified, drawn at 32 GUI pixels with full source dimensions; no custom art.

## Phase 7D

Maintainer confirmed direct-link playback works in game. The 7C CI failed on the bundled experimental Vorbis encoder's `l != csub` assertion during re-encoding an already imported OGG, not compilation. CodecSmokeTest now permits only this known assertion and still requires successful PCM decoding of that OGG and the original format checks. Select a linked entry in either list by clicking its text, then Delete import and confirm; test cancellation, saved selection, manual entries disabled, playlist with extra contents refused, and chain badges in both lists. The chain is hidden during icon hover/focus so transfer arrows stay clear.

## Phase 8A

Run musicHistoryTest and bundledCodecTest on both loaders. Windows CI now includes history/security regression checks. Tests verify unregistered and modified files survive deletion, additional playlist files prevent removal, registered unchanged imports can be removed, and 2000 deterministic small parser inputs. In game, import a new file, remove it with confirmation, verify old unregistered imports are still playable but not deletable through the UI. No external penetration test or OS sandbox validation has been completed.


## Rendering freeze and bottom-corner regression (2026-12-14)

Two Fabric sessions on Java 21 ended with a visual freeze reported by the maintainer, while input/audio remained responsive. Both logs show Dynamic Transforms UBO growth to 2048 and orderly shutdown, without a fatal Java exception. Growth alone does not establish a leak or identify the GPU. Mojang fixed similar graphical freezes for specific Intel devices in 1.21.8 (MC-295947, MC-296585); keep 1.21.6 until an explicit port is agreed. See https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-8 and https://bugs.mojang.com/browse/MC-297883. No driver diagnosis is established.

This change uses absolute GUI coordinates under a scoped identity matrix, skips clipping for fitting titles, merges glyph runs, caches pause collision placement and removes the bottom-edge inset. Bottom pause panels can use a smaller effective size if the preferred corner is obstructed; saved size is unchanged. Check all corners, sizes and GUI scales, long titles, buttons, seeking and inventory. Compare normal mode with a second run using -Dmusictoastenhanced.disableCustomToast=true (set JAVA_TOOL_OPTIONS temporarily in PowerShell; remove it afterward). This retains vanilla toast rendering and audio logic. Also compare vanilla 1.21.6 without mods, same GPU/settings, and vanilla 1.21.8 on a disposable world. Capture F3 GPU information and Windows Reliability Monitor if freezing persists. No in-game validation yet.

## Phase 8G — decoder selection and shutdown (supersedes historical external lookup instructions)

Use the verified packaged decoder by default. No automatic search of PATH, WinGet, or instance tools. The older setupFfmpeg task is still explicit developer tooling; its result must now be selected with `-Dmusictoastenhanced.ffmpeg=<absolute executable path>` in the actual game JVM if needed. No separate installation is required on supported packaged platforms. The standalone shell smoke test resolves the installed executable as an explicit override. See SECURITY_VERIFICATION_8G.md.


## Current decoder output (2026-12-18)

The previous Vorbis-conversion and PCM-retry notes above describe historical builds. Current local conversion and HTTPS import produce validated PCM WAV. Native compatible OGG and WAV still play directly. The standalone and explicit setup checks now verify PCM. See [the stability follow-up](FFMPEG_PCM_STABILITY_2026-12-18.md) for storage limits and current verification.
