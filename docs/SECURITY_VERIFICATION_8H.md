> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Phase 8H — import staging ownership and bounded history (2026-12-15)

Baseline 6e7a57dd194ceebec77450c7b20999b7a6b18f69; CI [49502571101](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49502571101) completed successfully for Fabric, NeoForge and Windows codecs. Maintainer reports no recurrence of visual freeze in latest test. Root cause not established; keep diagnostic switches. No new gameplay or UI behavior beyond requested history limit.

## Publisher checksum evidence
Maintainer supplied decoder-publisher-check.tsv after running the Gradle metadata check. All five baseline hashes match the checked-in manifest, all five Maven HTTPS hash fields empty and status UNAVAILABLE. No publisher checksum comparison succeeded and no mismatch was observed. This does not authenticate the binaries. Maven Central still lists JavaCPP FFmpeg 8.1.2-1.5.14; retain complete package without replacing or slimming components. Revisit at future updates; MTE-04/08 remain open.

## MTE-05/MTE-07 — import resource accounting and ownership
Previously the import cleanup recursively walked all entries in its staging directory. Although the directory is freshly generated and links are not followed by that walk, an unexpected file or directory added during the import could be removed. ImportStage now tracks only paths successfully created by this import using CREATE_NEW and NOFOLLOW_LINKS. Check canonical ordinary parent directories, remove only known ordinary files, then delete empty generated directories. Preserve unexpected contents, linked or nonordinary paths and old crash staging directories. A fixed warning indicates incomplete cleanup; a successful publication is not changed to failure solely because cleanup fails. No broad scavenging of user's files. This is best-effort protection against accidental extra contents; a local writer changing paths between checks remains outside the guarantee.

Check every storage addition against remaining capacity before adding, including existing generated imports, avoiding arithmetic overflow. Recheck aggregate existing storage just before publication, and reject publication if the nominal five-minute import deadline has already elapsed. Retain all per-transfer and conversion limits; synchronous DNS, a running conversion, filesystem operations, multiple game JVMs and concurrent local changes are not strictly bounded by this prepublication check. No cross-process storage lock or full filesystem sandbox. Existing import provenance/deletion registry stays unchanged.

## Requested history change
One shared production capacity of 16 for chronological history, Previous/Next navigation and distinct event/resource recency. Previously all three used 64. Keep true repeat plays as separate history events (required for chronological navigation), while repeated observation of the same active sound does not add another entry. Retain only the newest sixteen entries; older navigation becomes unavailable. Recency may allow repeats sooner in larger vanilla pools; local shuffle cycle unchanged. No limit change to selected library, imported playlist length or session audio cache (512 tracks).

## Regression checks
New tests: twenty plays retain the newest sixteen; Previous reaches the oldest retained entry, Forward remains correct, replay does not exceed cap. Staging cleanup removes only owned paths; unexpected file and nested folder preserved; CREATE_NEW refuses existing file; moved published folder retained; quota boundary/overflow/negative input rejected. Synthetic fixtures only, no external targets. New CI pending at report creation.

## Local check
JDK 21, PowerShell at repository root:
```powershell
git pull --ff-only origin main
.\gradlew.bat :fabric:musicHistoryTest :fabric:bundledCodecTest
.\gradlew.bat :fabric:runClient
```
Expect Import staging ownership and quota checks passed and BUILD SUCCESSFUL. Use copied/authorized media. Test repeated Next/Previous, native/local, shuffle/order and import a new test track from an authorized HTTPS example in SECURITY_MEDIA.md; check normal playback and deletion. Test closing Minecraft during copied-track preparation and compare ffmpeg processes/session directories before and after as in 8G. No need to retry unavailable publisher metadata immediately. Do not remove stale directories automatically.

## Remaining
MTE-03 OS-level containment and MTE-04 exact native advisory/provenance remain high/open; MTE-05/06 further stress and actual TLS fixture checks; MTE-07 cross-process races and crash recovery; MTE-08 independently authenticated signatures/checksums. No full penetration test or certification. Release hold, private repository, 0.6.0-dev, client-only and full FFmpeg package unchanged.

References:
- https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html
- https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/StandardOpenOption.html
- https://central.sonatype.com/artifact/org.bytedeco/ffmpeg/versions

## CI and subsequent report

CI [49504593918](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49504593918) passed Fabric, NeoForge and Windows. Maintainer reports intermittent crash in two launches; supplied log reaches history=37 and ends normally, indicating likely pre-8H session. Current build retest pending. See FREEZE_TRIAGE_2026-12-15.md. No high finding closed.
