> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Phase 8C — continued security verification (2026-12-14)

Baseline: `677d17be25b2cbed67c14b7c705bd356764995af`. Development 0.6.0-dev, Minecraft 1.21.6, Java 21. Repository remains private; no publication or release tag. Corrective work only.

## Maintainer decisions

Retain the complete existing JavaCPP FFmpeg platform archives. Do not remove ffprobe/JNI/other components, create an audio-only distribution or repack the dependency to reduce its size. Maven Central currently lists 8.1.2-1.5.14, while upstream FFmpeg lists 8.1.4 (2026-11-30). A compatible updated preset has not been established. Keep the current package and review availability and advisories at subsequent updates. This is a development decision, not a statement that the dependency is vulnerability-free or release-ready. Existing release gates, including native vulnerability remediation and isolation, remain open.

Sources checked 2026-12-14:
- https://central.sonatype.com/artifact/org.bytedeco/ffmpeg/versions
- https://ffmpeg.org/download.html
- https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/zip/ZipFile.html

## Confirmed evidence

CI [49262002780](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49262002780) succeeded in all three jobs (Fabric, NeoForge, Windows codecs). Both user-provided decoder-inventory.tsv files had 241 matching lines (header, 5 archives and 235 members). The five observed archive hashes are recorded in build.gradle as a regression baseline. They are NOT independently authenticated upstream hashes. No changes to classifier set, decoder binaries or compression.

## Changes and rationale

- MTE-08: verifyDecoderArchives enforces the exact five expected filenames and SHA-256 values before processResources and decoderInventory. Fail on missing, unexpected or modified archive. Never automatically replace the expected hashes when a download differs. This is build-time change detection against the observed baseline, not a complete supply-chain verification or runtime sandbox.
- MTE-05/MTE-06: Source.open now bounds actual reads to the observed file size / declared ZIP member size and rejects unexpected additional or truncated bytes. Full ZIP reads verify CRC32, which detects accidental corruption but is not cryptographic authenticity. ZIP catalog rejects duplicate names and opening a member rejects ambiguous matching entries. All existing path and size checks retained; no extraction of media member paths. Local concurrent writers and pre-open ZIP parsing remain residual risks.
- New disposable regression fixtures: valid ordinary and ZIP reads, growing/truncated ordinary files, damaged stored ZIP member, 4097 ZIP entries rejected. CodecSmokeTest prints the actual bundled executable version/build configuration and shared library versions; rejects a simple invalid media file. No exploit payloads or real user files. New tests are pending fresh CI; prior CI is not evidence for this commit.
- No native isolation implemented in this increment. Native decoder still runs with user's permissions. MTE-03/MTE-04 remain high priorities; MTE-05/06/07/08 remain partial/open. No independent penetration test or full CVE scan performed.

## Windows maintainer checks (only disposable data)

Close Minecraft. Use JDK 21, PowerShell at repository root.

```powershell
git pull --ff-only origin main
.\gradlew.bat :fabric:verifyDecoderArchives :neoforge:verifyDecoderArchives
.\gradlew.bat :fabric:musicHistoryTest :neoforge:musicHistoryTest
.\gradlew.bat :fabric:bundledCodecTest :neoforge:bundledCodecTest 2>&1 | Tee-Object -FilePath decoder-runtime-check.txt
```

All commands should finish BUILD SUCCESSFUL. Stop if a hash differs; do not bypass the check. Codec log should contain bundled windows-x86_64, ffmpeg version, configuration, library versions, invalid media rejected, real-media conversion and PCM fallback checks. Send decoder-runtime-check.txt (remove any personal paths if desired). Test logs and fixture directories are separate from tracks in the actual game.

Run ` .\gradlew.bat :fabric:runClient` (without diagnostic disable flags) and use only a test instance or a separate disposable test world with copies of media, not original personal files. Verify a known-good local MP3, WAV, OGG, a ZIP with a valid icon, and an authorized HTTPS example listed in SECURITY_MEDIA.md. Verify import offline after restart, Previous/Next/seek, deletion of a newly imported disposable file only, and preservation of an altered import and unrelated manual file. Never use real malicious media or attempt to access private network destinations. On a copied test pack, add an ordinary text file named invalid.ogg: it should be skipped with a fixed failure, other valid tracks still usable. Remove the test item manually afterward. If the interface freezes or conversion fails, send latest.log with personal paths redacted. Repeat NeoForge where practical.

For dependency provenance, independently compare the recorded archive hashes with verified publisher checksums/signatures or independently authenticated distribution. Matching reports alone do not prove authenticity. For macOS and Linux ARM64, actual codec/runtime and isolation tests still need access to those platforms; Windows CI covers Windows x64 only, Linux matrix uses its runner architecture. Do not mark the platform gate complete without evidence.

## Next steps

Review fresh CI results and local runtime version report. Continue resource accounting, cache cleanup, bounded worker cancellation, live TLS validation against authorized public fixtures, and platform-specific sandbox design. Recheck upstream package updates at every development update. Review licenses and exact native advisories before public release; do not treat deferral of a package upgrade as a resolved security finding.
