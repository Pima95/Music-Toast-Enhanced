# Phase 8 security audit — initial register

Scope: private Music Toast Enhanced code and disposable local fixtures only. Baseline 9a4ba48938c497d4e026ef168e1247e5beae4227. No testing of external systems, production machines or personal data. Severity is a preliminary engineering priority, not a CVSS assessment.

| ID | Priority | Finding | Action / evidence status |
|---|---|---|---|
| MTE-01 | High | Legacy filename alone authorizes deletion | Registry and SHA-256 integrity checks added; regression tests added, execution pending |
| MTE-02 | Medium | Windows temp diagnostic log can remain locked and mask result | Bounded stderr pipe and cleanup retry added; prior run 49150905526 failed; verification pending |
| MTE-03 | High | Native decoder processes untrusted bytes with user privileges | Restricted subprocess already present; OS sandbox and native dependency review remain open |
| MTE-04 | High | Exact native archive components and advisory coverage not independently verified | Inventory, scan and licensing review open |
| MTE-05 | Medium | Resource exhaustion and filesystem race residual risks | Bounds implemented; larger isolated stress and concurrency checks open |
| MTE-06 | Medium | Custom HTTP parser and media/metadata parsing need robustness coverage | Existing framing tests plus 2000 deterministic offline parser samples; live TLS/peer and malformed file checks remain open |
| MTE-07 | Medium | Cache/session cleanup and partial deletion recovery | Further review and tests open |

Existing evidence: prior Fabric and NeoForge builds succeeded, Windows codec job failed due locked diagnostic file. Maintainer confirmed linked playback and deletion UI in game. New tests are not claimed passed until CI results are inspected. Legacy imports retain playback but deletion is disabled; do not silently register preexisting files. Registry protects against accidental or remote-content-driven deletion; a malicious local process with write access is outside this guarantee.

No full penetration test or independent security certification has been performed. All release gates remain in force.
