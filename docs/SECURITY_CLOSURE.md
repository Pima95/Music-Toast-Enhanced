# Phase 8 closure checklist — 2026-12-17

Development only, no publication authorized. This is the finite remaining work list, not a certification or a change to RELEASE_GATES.md.

| Workstream | Verified evidence | Remaining closure condition |
| --- | --- | --- |
| Application input/ZIP/network/deletion | Prior phase 8 tests, maintainer deletion/import tests, structural normalized output validation CI 50147912106 | Final review of adversarial coverage and all open findings; no claim of exhaustive fuzzing |
| Resource/lifecycle | Bounds, cancellation/recovery, Windows job kill-on-close and forced exit; new current-JVM admission quota pending | Verify new quota regression; review residual storage after crash, limits and failure handling |
| Windows | AppContainer prototype/candidate, both-loader CI, two maintainer local synthetic tests | Real game conversion/import with explicit pinned sandbox, then production helper provenance/signing/distribution and default/failure policy |
| Linux x64 | Actual Bubblewrap boundary and conversion tests | Production availability/default/failure policy; Linux ARM64 remains blocked at hosted runner namespace preflight, requires a suitable real ARM64 host or explicit supported-platform decision |
| macOS Intel/ARM64 | Synthetic App Sandbox, actual ad hoc FFmpeg audio and seekable descriptors | Production signed helper and runtime integration, lifecycle, real host confirmation; not a deployed sandbox |
| Native dependencies | Five pinned archives, identical 235 member hashes, capability reports, candidate codec policy, initial advisory triage | Exact patch/backport and third-party component versions, update path and corresponding source/provenance; unresolved relevant vulnerabilities cannot be called fixed |
| Final phase 8 decision | Evidence consolidated in SECURITY_AUDIT.md and 8L/8M docs | Close or explicitly review residuals with maintainer; no high/critical findings silently accepted, do not mark gates complete on green smoke tests alone |

The experimental codec allowlist passed but excludes valid ADPCM; no default activation without a compatibility decision. The complete FFmpeg package and approved graphics remain unchanged. Production signing and ARM64 host access are external prerequisites; do not keep repeating the same failing hosted runner as a substitute. No mandatory further GPU test unless the incident recurs. Maintainer next useful Windows gameplay check: actual local MP3/MP4 (not only vanilla music) and direct HTTPS import in the pinned isolated Fabric launch, after CI confirms the new quota. Prior local test passed; this specifically verifies integration in game. No malicious media or security-setting changes.
