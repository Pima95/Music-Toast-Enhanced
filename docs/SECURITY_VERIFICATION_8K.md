> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Phase 8K — cancellation and current-session cleanup

Baseline 101b56ee278939e5be56bec27ce679b62792d633. CI [49509180380](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49509180380) passed Fabric, NeoForge and Windows. Maintainer reports no errors during 8J verification. Keep FFmpeg full package, 16-track history, UI, private repository and 0.6.0-dev unchanged.

## Changes
- Replace the uninterruptible synchronized conversion entry with a fair ReentrantLock and bounded polling. Check request cancellation/deadline before acquiring, while queued, during input copy, before launch, during process polling and before returning output. Only one decoder conversion at a time; shutdown stops the managed process as before. Import shares the existing five-minute deadline and distinguishes decoder deadline expiry as TIMEOUT. Local playlist generation changes cancel obsolete work without interrupting unrelated import requests; no PCM retry for cancelled work. Check generation again before caching or publishing. Existing active prepared tracks are not evicted. Small race between generation check and cache publication remains, bounded by existing cache cap.
- Track only generated current-session input/output paths (max 1024 outstanding names). Prune absent files, no per-audio-file unbounded JVM deleteOnExit registrations. Retry deletion of owned regular files; check canonical session and file paths; preserve unexpected contents and other sessions. Orderly shutdown tries to stop decoder then acquire conversion lock for up to five seconds and remove only registered files and the empty current directory. Locked files, still-live process, unavailable lock or unexpected contents can leave residue; this is intentional fail-safe behavior. Existing packaged decoder extraction cleanup is unchanged. No general temp-directory sweep.
- No automatic deletion of crash leftovers based on filename or age. A prior session may still have an orphaned native child, be a second JVM, or contain unrelated files. To investigate, use read-only PowerShell commands below; never delete all matching directories indiscriminately. Crash recovery remains partial until durable provenance and safe ownership can be established. No OS sandbox, hard CPU/RAM quota or hard wall-clock guarantee: synchronous DNS, native extraction, file I/O, process startup and diagnostic drain can overrun; process-tree termination is best effort.

## Tests
Disposable current-session ownership fixtures: 1100 create/delete cycles, preserve unknown file and second session, clean empty owned directory, reject pre-cancelled and expired requests. Actual bundled codec smoke cancellation during input-copy check, verify empty current workspace, then convert PCM successfully. These do not simulate a forced JVM crash, malicious local writer or prove active native termination in every OS. New CI pending.

## Maintainer verification
```powershell
git pull --ff-only origin main
.\gradlew.bat :fabric:musicHistoryTest :fabric:bundledCodecTest
.\gradlew.bat :fabric:runClient
```
Expect Audio session ownership, bounded registry and conversion cancellation checks passed; Cancelled conversion cleanup and subsequent decoder recovery passed. In a disposable game instance with copies of trusted music: change selected packs while preparing a longer track, verify the newest selection plays; then close Minecraft normally during preparation. Compare before/after with read-only commands:
```powershell
Get-Process ffmpeg -ErrorAction SilentlyContinue | Select-Object Id,StartTime
Get-ChildItem -LiteralPath ([IO.Path]::GetTempPath()) -Directory -Filter 'mte-audio-session-*' | Select-Object Name,LastWriteTime
```
Old paths and unrelated processes may exist. Report newly remaining paths/processes, do not terminate or remove unrelated data. No need to retry unavailable publisher checksum comparison.

## Remaining
MTE-03 OS-level containment and MTE-04 exact native advisory/provenance remain high/open; MTE-05/07 stress, hard cancellation and crash recovery partial; MTE-06 additional adversarial review; MTE-08 independent authentication. No release or version change; no security certification.

Follow-up: standalone shell smoke compiles AudioSession too. A second cancellation fixture exercises the post-launch check using the short generated source; it does not guarantee the child was still running when cancellation was detected.
