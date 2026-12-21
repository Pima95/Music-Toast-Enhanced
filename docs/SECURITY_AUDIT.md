> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Phase 8 security audit — initial register

Scope: private Music Toast Enhanced code and disposable local fixtures only. Baseline 9a4ba48938c497d4e026ef168e1247e5beae4227. No testing of external systems, production machines or personal data. Severity is a preliminary engineering priority, not a CVSS assessment.

| ID | Priority | Finding | Action / evidence status |
|---|---|---|---|
| MTE-01 | High | Legacy filename alone authorizes deletion | Registry and SHA-256 integrity checks added; regression tests added, automated tests passed in CI 49158087887; maintainer confirmed imported deletion in game |
| MTE-02 | Medium | Windows temp diagnostic log can remain locked and mask result | Bounded stderr pipe and cleanup retry added; prior run 49150905526 failed; Windows verification passed in CI 49158087887, 49246692981 and 49253002420 |
| MTE-03 | High | Native decoder processes untrusted bytes with user privileges | Restricted subprocess already present; OS sandbox and native dependency review remain open |
| MTE-04 | High | Exact native archive components and advisory coverage not independently verified | Matching inventories and CI 49262002780 confirmed; retain complete package 8.1.2-1.5.14 pending compatible verified update; advisory mapping and licensing open |
| MTE-05 | Medium | Resource exhaustion and filesystem race residual risks | Bounds implemented; larger isolated stress and concurrency checks open |
| MTE-06 | Medium | Custom HTTP parser and media/metadata parsing need robustness coverage | HTTP framing, TLS loopback, ZIP/size/CRC and 2,000 deterministic URL/Ogg samples passed. See the 2026-12-18 review below for further coverage |
| MTE-07 | Medium | Cache/session cleanup and partial deletion recovery | Further review and tests open |
| MTE-08 | Medium | Build integrity and dependency provenance | Gradle ZIP checksum pinned; observed decoder archive baseline enforced in 8C; fresh CI and independent upstream verification pending |

Existing evidence: prior Fabric and NeoForge builds succeeded, Windows codec job failed due locked diagnostic file. Maintainer confirmed linked playback and deletion UI in game. Runs 49158087887, 49246692981 and 49253002420 were inspected and all three jobs succeeded. See the dated phase 8B report for current evidence and open risks. Legacy imports retain playback but deletion is disabled; do not silently register preexisting files. Registry protects against accidental or remote-content-driven deletion; a malicious local process with write access is outside this guarantee.

No full penetration test or independent security certification has been performed. All release gates remain in force.

## Phase 8B — 2026-12-14

See [SECURITY_REPORT_2026-12-14.md](SECURITY_REPORT_2026-12-14.md). The decoder upgrade, exact binary advisory matching and OS isolation remain release blockers. CI 49262002780 completed successfully for Fabric, NeoForge and Windows. Both maintainer inventories matched in all 241 lines.

## Phase 8C — continued verification

See [SECURITY_VERIFICATION_8C.md](SECURITY_VERIFICATION_8C.md). Maintainer decision: no audio-only repackaging or removal of packaged components; retain current complete FFmpeg archives until a verified compatible update is available, review at subsequent updates. This is not closure of MTE-03 or MTE-04. Actual size/CRC checks and decoder archive baseline enforcement added; CI 49276128610 passed all three jobs; maintainer reports all requested local tests completed on 2026-12-14 (raw local decoder report not supplied in this turn). See [SECURITY_VERIFICATION_8D.md](SECURITY_VERIFICATION_8D.md).

## Phase 8E — transport and decoder resource checks

See [SECURITY_VERIFICATION_8E.md](SECURITY_VERIFICATION_8E.md). CI 49327123557 and 49332128758 succeeded. CI 49386152533 passed all three jobs. Maintainer approved the previous changes on 2026-12-15. No release blocker closed by this increment.

## Phase 8F — installed decoder integrity

See [SECURITY_VERIFICATION_8F.md](SECURITY_VERIFICATION_8F.md). Shared observed archive baseline enforced at build and before runtime extraction; rejected prepared audio is discarded if cache accounting fails. CI 49496261420 succeeded on Fabric, NeoForge and Windows. No high finding closed.

## Phase 8G — decoder launch and session lifecycle (2026-12-15)

See [SECURITY_VERIFICATION_8G.md](SECURITY_VERIFICATION_8G.md). Restricted child environment; packaged decoder required by default, explicit development override only; separate temporary audio session and orderly shutdown process termination. CI 49497680411 and maintainer Windows security/codec report passed. In-game shutdown verification interrupted by reported freeze; Maven comparison blocked by PowerShell policy, replaced by opt-in Gradle task. OS-level isolation and native advisory/provenance remain open.

Stabilization: see [FREEZE_TRIAGE_2026-12-15.md](FREEZE_TRIAGE_2026-12-15.md). No further security gate closed pending gameplay verification.

## Phase 8H — import staging ownership and bounded history (2026-12-15)

See [SECURITY_VERIFICATION_8H.md](SECURITY_VERIFICATION_8H.md). CI 49502571101 passed all three jobs; maintainer reports no recurrence of visual freeze in latest test. All five publisher checksum sidecars returned UNAVAILABLE in supplied TSV; baseline values unchanged, independent verification incomplete. Import cleanup limited to explicitly created files, quota arithmetic/recheck added. New tests pending CI. No high finding closed; release hold unchanged.

## Phase 8I — transport framing and shared import deadline (2026-12-15)

See [SECURITY_VERIFICATION_8I.md](SECURITY_VERIFICATION_8I.md). CI 49506426630 passed all three jobs. Latest supplied game log confirms compiled history capacity 16 and normal shutdown; intermittent freeze/crash root cause remains open. Reused chunk buffer, aggregate framing cap, strict UTF-8 and trailer checks, shared download deadline. New CI pending. No high finding closed; release hold unchanged.

## Phase 8J — actual TLS handshake fixtures (2026-12-15)

CI 49507577525 passed all three jobs for phase 8I. Maintainer reports almost all local checks performed, without individual results; outstanding local shutdown/import/stability evidence remains open. See [SECURITY_VERIFICATION_8J.md](SECURITY_VERIFICATION_8J.md). Shared production TLS configuration tested using isolated loopback fixtures, public-address selection tests, explicit connected peer check. New CI pending; no high finding closed.

## Phase 8K — cancellation and current-session cleanup (2026-12-15)

CI 49509180380 passed all three jobs for 8J; maintainer reports no errors in local verification. See [SECURITY_VERIFICATION_8K.md](SECURITY_VERIFICATION_8K.md). Interruptible conversion queue, generation-scoped cancellation, shared import deadline during decoder polling, bounded current-session file registry and best-effort orderly shutdown. New CI pending. Old crash directories preserved for explicit review, not blindly deleted. OS-level isolation and native advisory/provenance remain high/open.

## Phase 8L — initial Linux OS isolation (2026-12-15)

CI 49510186424 passed Fabric, NeoForge and Windows for phase 8K; maintainer reports all checks work. See [SECURITY_VERIFICATION_8L.md](SECURITY_VERIFICATION_8L.md). Explicit strict Linux Bubblewrap profile added, no fallback on failure; optional development test and runner capability gate. Compatibility mode remains default until platform verification and maintainer approval. Windows/macOS OS isolation unimplemented; MTE-03 remains high/open. New CI pending.

## Phase 8L — Windows native probe

Linux x64 sandbox and packaged conversion actually passed in CI 49511953734 (job 152428723375); all four jobs green. See [SECURITY_VERIFICATION_8L_WINDOWS.md](SECURITY_VERIFICATION_8L_WINDOWS.md). Added development-only native AppContainer/Job Object probe with dedicated Windows CI. No integration into decoder runtime yet; Windows and macOS isolation remain unresolved. MTE-03 remains high/open. New CI pending.

Windows probe first CI 49513644185: four ordinary/Linux jobs succeeded, native compile succeeded but CreateProcessW failed with Win32 203 before restriction checks. Add minimal AppContainer bootstrap environment and synthetic parent-marker noninheritance check; new CI pending. No high finding closed and no runtime changes.

Windows probe CI 49514340951: initial environment error 203 resolved for this run; process creation/token/job/resume reached, child did not exit within 15 seconds. Added bounded network fixture, positive listener controls and checkpoint diagnostics; strict explicit denial gate retained. No runtime changes, MTE-03 open.

Windows CI 49522090758 confirms token, filesystem and environment boundaries; loopback timed out with positive controls, job-close assertion failed on exit-code criterion. Added live hold handshake and job limit readback; added OS read-only no-exemption queries. A bounded loopback negative observation with independent configuration evidence is distinguished from explicit WSAEACCES; runtime network isolation still unverified. New CI pending. No MTE-03 closure or runtime changes.

Windows CI 49522975404: all five jobs succeeded; native prototype boundary checks and live job-close test passed, bounded loopback timeout supported by zero capabilities/no exemptions and positive controls. Added explicit actual bundled FFmpeg AppContainer codec fixture, Java validates generated audio; new CI pending. Development-only, not integrated in Minecraft. MTE-03 remains open.

Windows test follow-up: prior native boundary step succeeded; packaged codec step still running at inspection. Added bounded committed-memory enforcement regression using 128 MiB test job and fixed 160 MiB request, smaller allocation and host positive controls. Every child now verifies actual job limits before resume. New CI pending; no high finding closed and no runtime changes.

CI 49525560614 and 49525969916 all five jobs passed, actual bundled FFmpeg conversions inside Windows AppContainer and Java output validation passed; reduced test job memory limit enforced. Added allowlisted standard handles and bounded stderr diagnostics, invalid OGG and diagnostic overflow fixtures; new CI pending. Runtime helper integration, macOS, further Linux architectures and native advisory review remain release blockers. No high finding closed.

CI 49548384633 all five jobs succeeded; bounded diagnostic transport and invalid OGG rejection verified. Added explicit experimental Windows AppContainer broker through FfmpegDecoder, locally trusted helper hash, fixed commands, per-request ACL staging, bounded copy/output checks and cooperative cancellation. Both-loader actual Java codec CI added, pending. Default compatibility unchanged; native helper packaging/trust, forced-crash residue, platform and network verification remain open. No release gate closed.

CI 49550275160 all five jobs passed, experimental Windows Java decoder tested both loaders including actual conversions, wrong helper hash refusal, cancellation and Java cleanup. Added dedicated live-child pipe cancellation and native directory/profile cleanup-call regression; new CI pending. Forced process crash residue, helper distribution and remaining platform verification open. No high finding closed.

Run 49561865411 still active at inspection, boundary/standalone codec steps passed. Added separately compiled conversion-only Windows broker candidate, PE CFG/DEP/ASLR checks, fixture entrypoint rejection, exact-candidate both-loader codec regression and short-retention private CI artifact conditioned on success. Not signed, shipped or enabled; forced crash residue and platform verification still open. New CI pending.

CI 49561865411 completed: four jobs succeeded, Windows probe failed at Java live-descendant count assertion, with cleanup log confirming native termination/removal in finally. Both-loader runtime steps succeeded. Test now requires native signaled-handle evidence and all cancellation/cleanup conditions, with Java enumeration supplemental; new CI pending. No runtime fallback or release-gate change.

## Local native playback optimization (maintainer-approved 2026-12-15)

Replaces unconditional local normalization for compatible Ogg Vorbis and canonical PCM WAV with a byte-preserving current-session snapshot. See [NATIVE_LOCAL_PLAYBACK.md](NATIVE_LOCAL_PLAYBACK.md). Import from HTTPS still normalizes via FFmpeg; other codecs and rejected native formats still use the previous converter. Native decoders now see original local bytes in the Java process after structural checks; native path is not a sandbox and has a different residual-risk profile. Release gates remain open.

Maintainer confirmed in-game native local playback; CI 49581465828 native snapshots passed on Windows/Linux and both loader builds succeeded. Windows runtime codec steps succeeded; separate cancellation test still failed Java descendant-count assertion. Replaced that test's process enumeration with mandatory exact native job PID/accounting checks at resume and live EOF plus direct handle termination, existing status and cleanup conditions. New CI pending, conversion-only candidate not yet built/tested in CI. No release gate closed.

CI 49583046551: four jobs passed; Windows live cancellation failed exact membership query with ERROR_MORE_DATA. Added bounded detailed job accounting and executable basename diagnostics without relaxing one-member requirement. Separate Windows conversion-only candidate CI job enables independent build verification; live cancellation remains a required gate. No production enablement or release.

CI 49586185355: four jobs succeeded, probe failure identified conhost.exe as the second job member alongside expected probe.exe. Experimental DETACHED_PROCESS launch replaces CREATE_NO_WINDOW without relaxing token/job/handle checks. Candidate binary mitigations and negative dispatch assertions passed, but CI step propagated expected exit status; explicit success after assertions added. New CI pending; live cancellation, candidate runtime and subsequent gates remain open.

CI 49588166817 all six jobs passed, including live cooperative cancellation exact native membership, directory and profile cleanup call, conversion-only candidate hardening and actual both-loader codec tests. Maintainer approved refined graphics. Added enforced Windows child creation policy/readback and fixed synthetic denial fixture, and native macOS Intel/ARM64 and Linux ARM64 compatibility regression matrix with expected platform checks. New CI pending; crash residue, macOS/ARM64 isolation and native advisory/provenance remain open. No release gate closed.

CI 49606477490 Windows child creation prohibition verified (367), probe/candidate passed, macOS Apple Silicon and Linux ARM64 packaged codecs both loaders passed; Intel pending at inspection. Added required ARM64 Linux namespace regression and ad hoc signed macOS synthetic App Sandbox feasibility probe on both macOS architectures. Not FFmpeg containment on macOS, no default activation/distribution and no release gate closed. Windows forced crash residue remains open.

CI 49606477490 nine jobs passed; all five codec architectures verified. CI 49607616930 eight of nine passed including both synthetic macOS App Sandbox probes; ARM64 Linux isolation failed at Bubblewrap loopback setup (RTM_NEWADDR EPERM). Added independent ARM64 host diagnostic with mandatory isolation gate retained, and actual verified packaged macOS FFmpeg ad hoc app pipe conversion/read denial feasibility test. No production changes, no release gate closed; no claim of hardened-runtime production signing or macOS integration.

CI 49610413019 eight of nine jobs passed: actual ad hoc macOS sandboxed packaged decoder pipe conversion and explicit external read denial on both native architectures, Windows and x64 Linux regressions passed. ARM64 Linux independent preflight and isolation failed on host namespace setup; no policy bypass. Added macOS tail-index MP4/MOV read-only inherited fd conversion and seekable WAV result tests, pending CI. No default enablement, release or change to full FFmpeg package.

CI 49614219213 eight of nine passed including actual macOS Intel/ARM64 seekable MP4/MOV and WAV output. ARM64 Linux host namespace restriction still blocks mandatory isolation; no bypass. Added CI-only forced native broker exit regression and explicit expected SHA-256 option for maintainer Windows local smoke test; documentation identifies exact verified private candidate. New CI pending; forced exit does not establish profile/directory cleanup. No release gate closed, no production activation or graphics changes.

CI 49616092908: eight of nine jobs passed; Windows forced broker exit terminated the live synthetic child, with residue deliberately preserved; ARM64 Linux remains blocked by host namespace setup. Maintainer local Fabric runtime test passed in 57s (actual codec, wrong hash refusal, native snapshots, cancellation/cleanup/recovery). Added explicit pinned opt-in Fabric game launch and requested mode diagnostics. Actual isolated gameplay pending, crash residue and production distribution remain open. No change to full FFmpeg package or graphics; no gate closed.

CI 49642480308 eight of nine successful, ARM64 host restriction remains. Second maintainer runtime smoke passed; actual game logs confirm requested mode but only vanilla music. Rendering recurrence assessed separately. Phase 8M initial upstream review 2026-12-16: https://ffmpeg.org/security.html and https://ffmpeg.org/download.html?aemtn=tg-on list newer upstream 8.1 updates; NVD CVE-2026-64831 covers Vulkan HEVC decoder in 8.0–8.1.2, CVE-2026-65703 TDSC video decoder in 2.7–8.1.2, CVE-2026-107695 HLS demuxer before 8.1.3. Current fixed audio-only args, disabled hardware acceleration, explicit demuxer/protocol allowlist and no HLS reduce likely reachability, not proof of patch or non-reachability. Complete upstream package remains present by maintainer decision. Need map audio/demuxer and third-party advisories to exact five builds; newer upstream release is not proof of available matching Bytedeco classifiers. No gate closed and no package change.

CI [49770362615](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49770362615) eight of nine passed including both sprite tests; maintainer graphical retest positive. ARM64 Linux preflight and mandatory isolation still RTM_NEWADDR EPERM, no policy relaxation. Phase 8M: added per-member SHA-256 inventory, fixed informational capability probes across all five native runners, and initial [advisory triage](SECURITY_NATIVE_ADVISORIES_8M.md). New CI pending; no full SBOM, independent provenance or patch applicability claim. Complete FFmpeg archive set unchanged, no release gate closed.

CI 49780489811: eight of nine passed, all five native capability reports generated, ARM64 Linux namespace setup still blocked. Downloaded both inventory artifacts, identical 241-line reports with all 235 member hashes, inspected capability reports for all five platforms. Confirmed registration of adpcm_adx, mace6, hevc and tdsc; no conclusion of exploitability. Added test-only prospective audio decoder allowlist with benign positive/negative controls and mixed-video/audio coverage on all five native runners. No production policy or compatibility change, no gate closed.

CI 50117412080: candidate decoder allowlist passed all five native architectures, including explicit benign ADPCM exclusion and mixed MP4 probing evidence. Not enabled by default to preserve compatibility. Eight of nine jobs passed; Linux ARM64 host namespace gate remains open. Strengthened normalized output validation before publication, including full Ogg page integrity and bounded RIFF/PCM structure checks with cancellation/deadlines. Regression uses actual generated media across existing codec jobs; new CI pending. No new release gate closed.

CI 50147912106 eight of nine succeeded; all five native platforms and isolated Windows/Linux x64 smoke jobs passed normalized output validation. ARM64 namespace gate still blocked. Added 1.5 GiB per-current-JVM owned audio-session admission ceiling (1 GiB cache + 256 MiB input + 256 MiB output), worst-case reservation before snapshot/conversion, including surviving owned residue, and refusal to start new work while previous managed process remains alive. Small-limit deterministic test verifies exact boundary and deleted-file/residual accounting. This does not impose an OS quota, count other JVMs, decoder extraction/broker staging or old crash directories; native output polling is still not hard disk enforcement. Re-interruption during cooperative shutdown now proceeds to forced stop. New CI pending. No new release gate closed.

## 2026-12-18 — session accounting and test coverage

[CI 50172151278](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50172151278) on `58b1ad8` completed with seven successful jobs, one failure and one cancellation. The quota regression passed on Linux x64 and ARM64, Windows x64 and Intel macOS with both loaders. macOS ARM64 was cancelled without usable test evidence. Linux ARM64 passed the codec baseline but the Ubuntu 24.04 host denied Bubblewrap loopback setup (RTM_NEWADDR) even for the separate true probe. The x64 Ubuntu 26.04 test passed. Both Linux isolation jobs now target the corresponding [26.04 runners](https://github.com/actions/runner-images/issues/14747), require the boundary check and exercise both packaged loaders. An unavailable x64 sandbox can no longer skip the test and appear successful. No host policy changes.

A playback or import consumer can delete a finished output during admission accounting. The scanner now drops confirmed missing entries in the same pass, rejects unexpected types, and checks for cancellation and expiry every 16 entries. New regression tests cover a mid-scan deletion, exact residual budget, interruption, expiry, recovery and preservation of unexpected directories. The standalone codec script also compiles its required decoded-output test. Local Java 21 session tests and the script with external FFmpeg 7.1.6 passed. Packaged cross-platform results require a new CI run.

The [Windows game test](WINDOWS_LOCAL_ISOLATION_TEST.md#isolated-game-session-on-fabric) uses the previously pinned helper. Success messages now report format and method without title, filename or pack name, plus a separate post-publication import confirmation without the URL. Other diagnostics may still contain personal information. No graphics, bundled binaries, default isolation policy or release gates changed.

## 2026-12-18 — results on f6a5eb7 and pack input review

[Run 50249870378](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50249870378) passed all nine jobs. The 1.5 GiB session admission regression, cancellation, deadline, deletion during accounting and unexpected directory tests ran on both loaders on all five native targets.

- [Linux ARM64](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50249870378/job/154982376371) reported aarch64, Ubuntu 26.04, Bubblewrap 0.11.1 and kernel.apparmor_restrict_unprivileged_userns=1. The independent namespace check passed. The sandbox hid a private file, made the input and decoder read-only, allowed output writes and used a separate network namespace. The actual bundled decoder then passed on Fabric and NeoForge. [Linux x64](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50249870378/job/154982376505) passed the same boundary and codec checks. The earlier 24.04 host remains an example of a restricted configuration.
- [Windows](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50249870378/job/154982376482) passed AppContainer integration, cooperative cancellation and synthetic child termination on forced broker exit. Forced-exit residue remains a separate issue. The [candidate](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50249870378/job/154982376113) passed both-loader tests. The in-game maintainer test remains open.
- [Apple Silicon](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50249870378/job/154982376500) and [Intel](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50249870378/job/154982376607) passed both the synthetic App Sandbox probe and actual packaged decoder pipe and seekable descriptor feasibility tests.
- Input coverage includes changing file sizes, ZIP member CRC and entry limits, unregistered or modified import deletion refusal, preservation of unknown staged files, HTTP framing, transfer deadlines and local TLS identity checks. The 2,000 seeded inputs cover URL parsing and Ogg duration only. They do not measure other parsers or simulate a concurrent local attacker.

A separate local Java 21 test reproduced a title split inside a UTF-16 pair at the 160-unit boundary, a control-only title that hid the filename fallback and an unpaired surrogate. After correction all three returned encodable text. PackMetadataTest exercises these cases, optional and malformed properties, the 64 KiB UTF-8 limit, exact ZIP title keys, oversized ZIP metadata and both axes of the 2048-pixel icon limit. The standalone test passed locally and joins musicHistoryTest on both loaders. These additions follow the run above. See [remaining conditions](SECURITY_CLOSURE.md).


## FFmpeg fatal-exit follow-up — 2026-12-18

The maintainer reported a repeated Windows fatal application exit in the extracted FFmpeg process. [PCM-only conversion and diagnostics follow-up](FFMPEG_PCM_STABILITY_2026-12-18.md) removes normal and test encoder requests for experimental Vorbis, preserves native compatible OGG/WAV playback, and changes new HTTPS imports to validated WAV. Standalone regressions passed using system FFmpeg and the hash-verified packaged Linux x64 FFmpeg 8.1.2. [Run 50254423293](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50254423293) passed all nine jobs on code commit `615706d`. The updated Windows candidate passed both-loader tests. Actual Windows gameplay/HTTPS and event-viewer confirmation remain pending. No archive or sandbox-policy relaxation, release or gate closure.
