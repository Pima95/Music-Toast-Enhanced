> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Phase 8B — security review and remediation status

Date: 2026-12-14. Baseline: `05f8dde4211e01f2d41660c6e1f0096a4c4855f4` (main, private), Minecraft 1.21.6, Java 21, Fabric and NeoForge, 0.6.0-dev. Feature freeze and all release gates remain in force. This is a targeted defensive source review and public advisory triage, not a penetration test or security certification.

## Executive decision

**Public release remains blocked.** Phase 8A automated evidence is confirmed, and the maintainer confirmed deletion of imported files in game. The maintainer also confirmed the rendering correction and that the creative inventory visibility depended on available GUI space. Neither observation establishes security of native decoding. The most important unresolved risks are native decoder isolation and exact dependency provenance/vulnerability matching.

## Evidence and scope

Reviewed SafeMediaUrl, DirectMediaImport, ImportedMedia, LocalTrackLibrary (including previous catalog review), FfmpegDecoder, BundledFfmpeg, LocalAudio, TrackMetadata, PackIconImage, OggVorbisDuration and build/dependency declarations. Reviewed the existing security register, release gates, decoder dependency and license documentation. No external systems probed; no personal files or production machines tested.

- [CI 49158087887](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49158087887): phase 8A, Fabric, NeoForge, Windows success.
- [CI 49246692981](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49246692981): optimization increment, three jobs successful.
- [CI 49253002420](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49253002420): rendering increment, all three jobs completed successfully.
- Existing regression suite checks import provenance, changed/extra files, HTTP framing, 2,000 deterministic small inputs, media catalog, metadata, icon thumbnail and actual packaged conversion fixtures. These are bounded regressions, not comprehensive fuzzing.
- New increment: fresh CI and manual testing pending at report creation. Do not equate adding tests with passing them.

## Threat model and reviewed boundaries

| Surface | Existing safeguards | Remaining limitations |
|---|---|---|
| HTTPS and playlist | HTTPS 443, hostname/certificate checks, public IPv4 check and connection to selected address, no redirects/proxy, independent member validation, bounded response/framing | DNS/TLS wall-clock deadline not absolute, live TLS/peer and atypical transport tests pending; network visibility to remote host |
| Local files and ZIP | canonical ordinary paths, bounded entries and input sizes, no member path extraction, checked streams | filesystem races with local writers, concurrent preparation and aggregate I/O/stress testing |
| Imported deletion | registry fingerprint, verification before/after isolation, strict membership, no recursive deletion of user folders | partial-delete recovery, local writer can change both registry and contents; legacy imports deliberately protected |
| Native decoder | separate process, no shell, explicit format, restricted protocols, bounded output and diagnostics, timeout, normalized output | same OS user privileges; no OS sandbox; allocation option is per allocation rather than total; native dependencies and decoder output are not inherently trusted |
| Icons and metadata | size and dimensions limits; bounded metadata, control-character filtering, no native decode of arbitrary original icon | JVM image provider robustness and render-thread latency, corpus and memory pressure checks |
| Build and distribution | pinned version coordinates, read-only workflow token, private repository | pinned coordinates alone do not authenticate artifacts; wrapper JAR and third-party action verification, dependency verification, binary provenance, licenses and SBOM pending |

## Register

| ID | Priority | Status / next action |
|---|---|---|
| MTE-01 | High | 8A remediation implemented, automated regression green and deletion UI confirmed; keep partial recovery/local race risk under MTE-07 |
| MTE-02 | Medium | bounded diagnostic pipe and cleanup retry implemented; Windows CI green |
| MTE-03 | High | OPEN / release blocker: validate actual OS sandbox, process lifecycle and resource restrictions on each platform |
| MTE-04 | High | OPEN / release blocker: FFmpeg update and exact component advisory mapping; new inventory is an evidence collection step |
| MTE-05 | Medium | OPEN: aggregate storage/CPU/RAM, cancellation, stale worker jobs and concurrency; nominal network/import deadlines are not strict end-to-end bounds |
| MTE-06 | Medium | PARTIAL: existing offline checks green, new icon input boundary tests pending; live TLS, archive, image, metadata and malformed media coverage to expand |
| MTE-07 | Medium | OPEN: cache cleanup and recovery after partial deletion; test disposable fixtures only |
| MTE-08 | Medium | PARTIAL: build integrity; official Gradle ZIP checksum pinned in this increment, full dependency/CI provenance still pending |

Priority is engineering triage, not a CVSS score. No claim that all high issues are resolved.

## Dependency inventory and public advisory review

Declared package: org.bytedeco:ffmpeg:8.1.2-1.5.14, non-GPL platform classifiers windows-x86_64, linux-x86_64, linux-arm64, macosx-x86_64, macosx-arm64; transitive resolution disabled for these archives. Actual archive bytes, build configuration, native library versions and transitive OS dependencies must be confirmed. The new Gradle decoderInventory task records SHA-256 for each resolved archive and member names/sizes without running binaries. CI uploads the reports privately. An observed hash is not independent verification and a member list is not a complete SBOM or a CVE scan.

Upstream [FFmpeg downloads](https://www.ffmpeg.org/download.html) identifies 8.1.4, released 2026-11-30, as current stable on the 8.1 branch. [Maven Central](https://central.sonatype.com/artifact/org.bytedeco/ffmpeg/versions) lists 8.1.2-1.5.14 as the current package located during this review. A compatible newer preset was not established. Do not invent a dependency version or substitute an unverified binary.

Public advisories reviewed on 2026-12-14:
- [FFmpeg security](https://www.ffmpeg.org/security.html) — upstream fix index.
- [Debian FFmpeg tracker](https://security-tracker.debian.org/tracker/source-package/ffmpeg) — distribution-specific status; not a certification of JavaCPP archives.
- [CVE-2026-64835](https://security.julialang.org/advisories/JLSEC-2026-1177/index.html) — audio decoder memory-safety advisory covering upstream versions through 8.1.2; applicability to our particular binaries and reachable formats is not established.
- [CVE-2026-66041](https://github.com/advisories/GHSA-frhp-m687-9g3q) and [CVE-2026-66038](https://github.com/advisories/ghsa-8mx4-8xfc-qr43) — additional video/subtitle-related upstream advisories; fixed-format/audio-only pipeline reduces exposure but cannot establish non-applicability by itself.

Do not infer that 8.1.4 resolves every listed or future issue. Obtain a verified updated preset or reproducible patched native build, identify actual library versions/build flags, match upstream fixes and component advisories, review licensing, run codec tests for all declared architectures. No decoder upgrade performed in this increment. For development testing use only trusted/authorized media and disposable fixtures.

## Changes in this increment

1. Pin Gradle 8.14.3 binary distribution SHA-256 to official value bd71102213493060956ec229d946beee57158dbd89d0e62b91bca0fa2c5f3531. Wrapper verifies fresh downloads; this does not verify already extracted caches or the wrapper JAR itself.
2. Enforce the 4 MiB icon input bound inside PackIconImage.decode as defense in depth, independently of the caller; reject empty/null data. Add offline size regression checks (empty and oversized). No change to valid thumbnails.
3. Add decoderInventory task and private CI artifact for each loader. Archive/member listing is evidence collection, not an external scanner, signature verification or attestation.
4. Update initial audit and phase 8A release-gate evidence. Leave all other security gates open.

## Isolation and supply-chain options

Windows: evaluate Microsoft AppContainer/LPAC with no network capability and explicit working-directory access; validate process termination and memory/CPU controls independently. Linux: evaluate an unprivileged Landlock-based or equivalent maintained sandbox; ensure actual kernel support, deny network and constrain filesystem access. macOS: evaluate supported sandboxed helper architecture and required signing/distribution constraints; no platform-equivalent guarantee has been demonstrated. Do not silently downgrade isolation when claiming protected mode. All designs must preserve codec compatibility and be validated on clean supported systems. No sandbox has been implemented in this increment.

Gradle: generate and independently verify dependency checksums/signatures before enforcing verification metadata; review action pinning and wrapper JAR separately. A checksum generated from the same untrusted download is not independent evidence. Review FFmpeg corresponding sources and licensing for every archive before release.

## Validation instructions (Windows, repository root, JDK 21)

```powershell
git pull origin main
.\gradlew.bat :fabric:musicHistoryTest :fabric:bundledCodecTest :neoforge:musicHistoryTest :neoforge:bundledCodecTest
.\gradlew.bat :fabric:decoderInventory :neoforge:decoderInventory
.\gradlew.bat :fabric:runClient
```

Reports: fabric/build/reports/security/decoder-inventory.tsv and neoforge/build/reports/security/decoder-inventory.tsv. Verify five expected classifiers, review exact entries and hashes. Repeat authorized import, playback, icon, deletion and legacy protection on copies; repeat on NeoForge. Future isolated tests must cover invalid transport, TLS failures, bounded ZIP/media/image/metadata inputs, concurrent refresh/deletion and recovery. No live malicious content or external target testing is required.

## Sources and further reading

- https://gradle.org/release-checksums/ — official 8.14.3 binary checksum.
- https://docs.gradle.org/current/userguide/dependency_verification.html — checksum/signature verification and trust review.
- https://learn.microsoft.com/en-us/windows/win32/secauthz/appcontainer-isolation — Windows isolation model.
- https://docs.kernel.org/userspace-api/landlock.html — Linux access control.
- https://cheatsheetseries.owasp.org/cheatsheets/File_Upload_Cheat_Sheet.html — defense in depth, limits and sandboxing.
- https://ffmpeg.org/legal.html — redistribution review.

## Next gate

Review fresh CI results and inventory artifacts. Prioritize MTE-04 and MTE-03 together, followed by bounded regression expansion and cache/recovery. Document results with exact commit, run, platform and date. Phase 8 cannot be completed until high/critical findings are resolved and actual isolation is validated or the maintainer explicitly revises the release scope. No publication, tags, visibility changes or version bump.
