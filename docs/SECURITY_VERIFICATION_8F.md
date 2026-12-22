> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Phase 8F — installed decoder integrity (2026-12-15)

Baseline ececbf704798e5297ae88e09487d59e0116c48ee. Previous phase 8E CI [49386152533](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49386152533) succeeded in Fabric, NeoForge and Windows codecs. Maintainer approved previous changes and requested title panel interaction, implemented separately in baseline. Version 0.6.0-dev, private, client only, complete FFmpeg 8.1.2-1.5.14 retained.

## MTE-08 — runtime integrity
The Gradle archive verification protected compilation but did not check the actual embedded archive at runtime. Move the five previously observed SHA-256 values unchanged to one checked-in properties resource shared by Gradle and the runtime. Validate the entire compressed archive against its expected hash before any ZIP parsing or native extraction, using a staged copy in the fresh per-process decoder directory. Cap compressed input at 64 MiB (all observed archives below 30 MiB); retain existing 512 MiB extracted-byte limit and strict flat native filenames. Reject a missing/malformed baseline, changed archive or oversized archive. Failure raises an exception instead of silently falling back to an external decoder on a hash mismatch. Remove staged file after successful extraction; best-effort cleanup on failure without masking the original exception. Existing executable selection rules for a genuinely absent packaged archive or explicit external override remain unchanged.

This is observed-baseline consistency, not publisher authentication or signature verification. A party able to replace both mod and manifest, or modify extracted files afterwards, is outside this guarantee. No runtime hash of all extracted libraries per conversion; no OS sandbox. One additional bounded copy/hash per JVM, only on decoder initialization, not per frame or track. No decoder binaries removed, replaced or repackaged.

## MTE-07 — cache failure path
If a prepared audio file cannot be sized or fails cache quota accounting, discard it before propagating the error. The current lifetime cache limits and no-eviction-of-playing-audio policy remain. Crash recovery and stale session cleanup still open.

## Tests and verification
Synthetic four-byte fixtures check exact copy, altered digest, size limit, absent baseline and empty input; no real user files or native execution in these fixtures. Existing bundledCodecTest exercises actual extraction and conversion through the new verification. New CI pending at report creation. 
Run on Windows JDK 21:
```powershell
git pull --ff-only origin main
.\gradlew.bat :fabric:verifyDecoderArchives :fabric:musicHistoryTest :fabric:bundledCodecTest
.\gradlew.bat :neoforge:verifyDecoderArchives :neoforge:musicHistoryTest :neoforge:bundledCodecTest
.\gradlew.bat :fabric:runClient
```
Expect BUILD SUCCESSFUL and Decoder archive integrity and size checks passed. Do not edit the manifest to suppress mismatches. Verify menu hover and click Previous/Play-Pause/Next, local and vanilla tracks, normal menu buttons and title/master switch. Gameplay HUD remains noninteractive. 

## References
https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/security/MessageDigest.html
https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html

## Outstanding release blockers
MTE-03 OS-level containment and MTE-04 exact native advisory/provenance remain high/open. MTE-05/06 further stress, live authorized TLS and parser verification; MTE-07 safe crash recovery; MTE-08 independent publisher verification. No full penetration test or security certification. Release gates unchanged. 
