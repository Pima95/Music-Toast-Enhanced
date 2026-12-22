> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Phase 8 closure checklist — 2026-12-18

Development only, no publication authorized. This is the finite remaining work list, not a certification or a change to RELEASE_GATES.md.

[Run 50249870378](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50249870378) passed all nine jobs on `f6a5eb7`. The table distinguishes tested configurations from remaining release work.

| Workstream | Verified evidence | Remaining closure condition |
| --- | --- | --- |
| Application input/ZIP/network/deletion | File, ZIP, deletion, TLS and bounded parser checks in CI 50249870378. Maintainer deletion/import tests and normalized output validation | Review remaining input risks including changes by other programs during file operations. Track folder/ZIP metadata and icon tests in musicHistoryTest |
| Resource/lifecycle | Bounds, cancellation/recovery, Windows job kill-on-close and forced exit; 1.5 GiB per-JVM admission, deletion during accounting, expiry and cancellation passed on all five targets | Review crash residue, staging outside this quota, storage limits and failure handling |
| Windows | AppContainer prototype/candidate, both-loader CI, two maintainer local synthetic tests | [In-game conversion and import](WINDOWS_LOCAL_ISOLATION_TEST.md#isolated-game-session-on-fabric) with the pinned sandbox, then production helper provenance/signing/distribution and default/failure policy |
| Linux x64 and ARM64 | Mandatory Bubblewrap boundary and both-loader conversion passed on Ubuntu 26.04 x64 and ARM64 | Document host requirements, support for restricted hosts, defaults and failure policy. Ubuntu 24.04 ARM64 runner still lacks the required namespace permissions |
| macOS Intel/ARM64 | Synthetic App Sandbox, actual ad hoc FFmpeg audio and seekable descriptors | Production signed helper and runtime integration, lifecycle, real host confirmation; not a deployed sandbox |
| Native dependencies | Five pinned archives, identical 235 member hashes, capability reports, candidate codec policy, [source recipe review](SECURITY_NATIVE_ADVISORIES_8M.md#recipe-and-binary-evidence) and initial advisory triage | Exact patch/backport and third-party component versions, update path and corresponding source/provenance; unresolved relevant vulnerabilities cannot be called fixed |
| Final phase 8 decision | Evidence consolidated in SECURITY_AUDIT.md and 8L/8M docs | Close or explicitly review residuals with maintainer; no high/critical findings silently accepted, do not mark gates complete on green smoke tests alone |

The experimental codec allowlist passed but excludes valid ADPCM; no default activation without a compatibility decision. The complete FFmpeg package and approved graphics remain unchanged. Production signing remains open. The 24.04 ARM64 host failure remains documented independently of tests on newer images. No mandatory further GPU test unless the incident recurs. The next maintainer check is one [Windows gameplay session](WINDOWS_LOCAL_ISOLATION_TEST.md#isolated-game-session-on-fabric) with a personal track and a direct HTTPS import. No malicious media or security-setting changes.


### FFmpeg stability follow-up

[PCM-only conversion](FFMPEG_PCM_STABILITY_2026-12-18.md) addresses the known encoder assertion reached by the old smoke tests. All nine [packaged CI jobs](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50254423293) passed on `615706d`, including both-loader PCM import and Windows candidate checks. Review the PCM size/track-duration trade-off and the maintainer Windows gameplay/HTTPS result before closing stability.
