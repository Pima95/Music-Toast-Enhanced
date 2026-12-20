# Release hold — phases 8 through 11

Maintainer decision, 2026-12-13: no public release, no public repository visibility change, no release tag/upload until every gate below is complete and the maintainer explicitly approves. The maintainer selected version 1.0.0 and authorized porting on 2026-12-20. Feature freeze and public release hold remain in force. This is a project policy, not an enforced GitHub permissions rule.

## 8 — security
- [x] Initial source review and threat register.
- [x] Verify phase 8A registry, bounded diagnostics and parser tests on Linux and Windows (CI 49158087887; subsequent runs 49246692981 and 49253002420 green; maintainer confirmed deletion UI).
- [ ] Expanded isolated adversarial/fuzz tests of file, ZIP, metadata, icon, network and deletion paths; document results and retest fixes.
- [ ] Inventory exact binary components, dependencies and versions; scan current advisories, including bundled native libraries; remediate relevant findings.
- [ ] Evaluate and validate decoder OS isolation on each supported platform; document residual risks and obtain approval.
- [ ] Review quotas, temporary storage, resource consumption and cancellation; no unresolved high/critical findings.

## 9 — stabilization
- [ ] Green build and all test jobs for both loaders, including Windows.
- [ ] Remove temporary development keyboard controls; no new UI features.
- [ ] Clean installation tests, offline and online import, saved settings, audio controls and repeat/ordering; long sessions and large catalogs.
- [ ] Compatibility with standard resource packs and representative mods; document limitations.
- [ ] Windows/Linux/macOS supported architecture tests, crashes and regressions reviewed.

## 10 — release preparation
- [ ] Verify decoder redistribution obligations and complete corresponding source, notices and provenance for each archive; reconcile the [third-party register](../THIRD_PARTY_NOTICES.md), inspect both final JARs and nested notices, verify durable source distribution and review asset provenance and patent obligations.
- [ ] Verify exact JAR sizes, contents and hashes; platform upload limits.
- [ ] Update README, changelog, platform descriptions and support/security reporting instructions.
- [x] Agree mod version (1.0.0).
- [ ] Prepare private candidate artifacts, no release.

## 11 — porting
- [ ] Agree exact Minecraft versions and loader/architecture matrix with maintainer.
- [ ] Port in order, repeat phases 8–10 checks for every supported target.
- [ ] Record tested versions and any exclusions; no untested compatibility claims.
- [ ] Final maintainer acceptance of all four phases before any public publication.

A green build is necessary but not a security certification. Unfinished evidence must remain open. No autonomous release.
