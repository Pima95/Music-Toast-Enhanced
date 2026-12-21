> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Phase 8G — decoder launch and session lifecycle (2026-12-15)

Baseline e7447fd7754ee4c8752edce2568a1dccba13afae. CI [49496261420](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49496261420) succeeded: Fabric, NeoForge and Windows codecs. New CI pending. No new GUI features. Keep private repository, 0.6.0-dev, client-only, and complete unchanged FFmpeg 8.1.2-1.5.14. Maven Central review 2026-12-15 still lists that preset; no compatible newer preset established.

## Findings and remediation

- MTE-03/MTE-08: previously copied the entire process environment and extended inherited library search paths. Construct a minimal child environment instead: bundled/external executable directory, limited system search directories, private temporary workspace and OS launch necessities (Windows SystemRoot/WINDIR/SystemDrive if present; Unix fixed locale). Do not intentionally inherit arbitrary credentials, proxy settings, FFREPORT, LD_PRELOAD or DYLD_INSERT_LIBRARIES. The JDK/OS may supply required variables and platform loader behavior still applies. This does not deny access to user files or network at OS level.
- MTE-08: remove automatic fallback to tools/ffmpeg, WinGet or PATH when the packaged decoder is missing. Fail closed; only an explicit absolute, existing executable JVM override is allowed for development. requireBundled remains authoritative in CI. The older setupFfmpeg developer utility is still available, but its result needs an explicit override. Unsupported systems without a verified packaged decoder cannot use local/import conversion by default. This is a deliberately conservative compatibility decision, not a binary update.
- MTE-07: generated input/output now live in a fresh per-JVM temporary audio session directory, registered for orderly exit cleanup. No broad deletion of system temp or user's tracks; no attempt to scavenge old crash directories based on name alone. Native working directory and temp variables use this session. Keep session cache size/count limits. Check output file type again after process completion. Close unused stdin immediately.
- MTE-05/MTE-07: track the single managed conversion process under a separate launch/shutdown lock. Orderly JVM exit stops the visible process tree best effort, and a still-alive previous process blocks a new launch. Keep existing deadline and diagnostic bounds. Forced termination, detached children, concurrent local modification and crash recovery remain open. No OS-enforced CPU/RAM quotas.
- New synthetic environment tests cover Windows/Linux/macOS map behavior; real codec smoke checks successful conversion and an empty current temporary audio directory after deleting all test outputs. Synthetic map tests are not proof of actual OS isolation. No malicious real media, external target probing or independent penetration test.

## Isolation assessment

Windows AppContainer/LPAC requires a native process launcher, explicitly scoped file ACLs/capabilities and actual token verification. A Job Object can add resource/process-tree limits but is not a filesystem sandbox. Linux Landlock requires actual kernel ABI checks and a native launcher; TCP restrictions alone are not all-network isolation. macOS requires a supported sandboxed helper and packaging/signing validation. None of these is implemented or validated in this increment. Do not equate environment filtering with a sandbox. Keep MTE-03 high/open. MTE-04 native advisory/provenance remains high/open; MTE-05/06/07/08 partial.

References:
- https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/ProcessBuilder.html
- https://learn.microsoft.com/en-us/windows/win32/secauthz/implementing-an-appcontainer
- https://docs.kernel.org/userspace-api/landlock.html
- https://central.sonatype.com/artifact/org.bytedeco/ffmpeg/versions

## Maintainer-only Windows checks

JDK 21, PowerShell at repository root:
```powershell
git pull --ff-only origin main
.\gradlew.bat :fabric:musicHistoryTest :fabric:bundledCodecTest :neoforge:musicHistoryTest :neoforge:bundledCodecTest 2>&1 | Tee-Object -FilePath security-8g-runtime.txt
```
Expect BUILD SUCCESSFUL, bundled windows-x86_64, Decoder archive integrity, size and environment checks passed, and Temporary conversion cleanup passed for both loaders. Send the log with personal paths redacted if desired; no credentials or arbitrary environment dump needed.

For the actual game, close other MTE instances and note existing FFmpeg processes and session directories using:
```powershell
Get-Process ffmpeg -ErrorAction SilentlyContinue | Select-Object Id,StartTime
Get-ChildItem -LiteralPath ([IO.Path]::GetTempPath()) -Directory -Filter 'mte-audio-session-*' | Select-Object Name,LastWriteTime
```
Run `.\gradlew.bat :fabric:runClient`. In a test instance, use copied trusted audio and the authorized HTTPS example in SECURITY_MEDIA.md. Ensure local and imported tracks play; change playlist while preparing, close via Quit Game while a longer copy is being prepared, then run the same read-only commands again. No newly created decoder process should remain and the current session directory should be gone or empty after orderly JVM exit. Preexisting sessions and unrelated FFmpeg processes are not evidence of this run. Do not terminate other processes, delete arbitrary folders, or force-close a real world for this check. Send the relevant output and latest.log if cleanup fails. Repeat on NeoForge if possible. Verify ordinary client-only multiplayer against an authorized unmodified server separately. Do not claim other architectures have passed without actual evidence.

## Remaining
Independent publisher hash/signature and exact native CVE/licensing review, OS sandbox design and validation, crash recovery without unsafe deletion, actual TLS certificate/peer rejection tests, large-library stress. All release gates remain in force; no version, visibility or release changes.

## Separate Maven checksum comparison

Direct HTTPS .sha256 sidecars for all five exact archives were inaccessible from the review environment on 2026-12-15. No independent match is claimed. The optional read-only `tools/Verify-DecoderPublisherHashes.ps1` compares the checked-in manifest to Maven Central's sidecars, with no executable download, no baseline writes, no redirects and no SHA-1 substitution. Run `& .\tools\Verify-DecoderPublisherHashes.ps1` from the repository root in an ordinary PowerShell terminal. The TSV `decoder-publisher-check.tsv` distinguishes MATCH, MISMATCH, UNAVAILABLE and INVALID_RESPONSE. A match is corroboration against repository HTTPS metadata, not trusted signing-key verification. Send the report even if the endpoints are unavailable; never bypass a mismatch. No weakening of execution policy or TLS settings is required.

## Local evidence and follow-up (2026-12-15)

Maintainer supplied security-8g-runtime.txt: BUILD SUCCESSFUL in 49s, both loader security suites including 2,000 deterministic parser inputs, five archive hashes, bundled Windows x64 actual FFmpeg 8.1.2, MP3/MP4/MOV/ZIP MOV, imported OGG PCM recovery and temporary conversion cleanup passed. Actual library versions: avutil 60.26.102, avcodec 62.28.102, avformat 62.12.102, avdevice 62.3.102, avfilter 11.14.102, swscale 9.5.102, swresample 6.3.102. Local in-game shutdown check not completed due reported freeze. CI [49497680411](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49497680411) passed all three jobs. PowerShell script blocked by execution policy; no sidecar match yet. The optional Java/Gradle command ` .\\gradlew.bat :fabric:decoderPublisherCheck` replaces the need to execute a PowerShell script, writes decoder-publisher-check.tsv at repository root and never changes Windows policy, baseline or native binaries. It uses standard HTTPS validation and bounded reads, no redirects. A missing sidecar is incomplete even if Gradle finishes successfully. See [FREEZE_TRIAGE_2026-12-15.md](FREEZE_TRIAGE_2026-12-15.md).
