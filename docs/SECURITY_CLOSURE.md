# Phase 8 closure checklist — 2026-12-18

Development only, no publication authorized. This is the finite remaining work list, not a certification or a change to RELEASE_GATES.md.

| Workstream | Verified evidence | Remaining closure condition |
| --- | --- | --- |
| Application input/ZIP/network/deletion | Prior phase 8 tests, maintainer deletion/import tests, structural normalized output validation CI 50147912106 | Final review of adversarial coverage and all open findings; no claim of exhaustive fuzzing |
| Resource/lifecycle | Bounds, cancellation/recovery, Windows job kill-on-close and forced exit; 1.5 GiB current-JVM admission regression passed on four architectures in CI 50172151278 | Confirm macOS ARM64 and the new interruptible accounting tests in CI. Review crash residue, limits and failure handling |
| Windows | AppContainer prototype/candidate, both-loader CI, two maintainer local synthetic tests | [In-game conversion and import](WINDOWS_LOCAL_ISOLATION_TEST.md#isolated-game-session-on-fabric) with the pinned sandbox, then production helper provenance/signing/distribution and default/failure policy |
| Linux x64 and ARM64 | x64 boundary and conversion passed. ARM64 compatibility passed, Ubuntu 24.04 ARM64 namespace preflight denied | Verify Ubuntu 26.04 ARM64 and x64 mandatory isolation on both loaders. Document production availability, defaults and failure policy |
| macOS Intel/ARM64 | Synthetic App Sandbox, actual ad hoc FFmpeg audio and seekable descriptors | Production signed helper and runtime integration, lifecycle, real host confirmation; not a deployed sandbox |
| Native dependencies | Five pinned archives, identical 235 member hashes, capability reports, candidate codec policy, initial advisory triage | Exact patch/backport and third-party component versions, update path and corresponding source/provenance; unresolved relevant vulnerabilities cannot be called fixed |
| Final phase 8 decision | Evidence consolidated in SECURITY_AUDIT.md and 8L/8M docs | Close or explicitly review residuals with maintainer; no high/critical findings silently accepted, do not mark gates complete on green smoke tests alone |

The experimental codec allowlist passed but excludes valid ADPCM; no default activation without a compatibility decision. The complete FFmpeg package and approved graphics remain unchanged. Production signing remains open. The 24.04 ARM64 host failure remains documented independently of tests on newer images. No mandatory further GPU test unless the incident recurs. The next maintainer check is one [Windows gameplay session](WINDOWS_LOCAL_ISOLATION_TEST.md#isolated-game-session-on-fabric) with a personal track and a direct HTTPS import. No malicious media or security-setting changes.
