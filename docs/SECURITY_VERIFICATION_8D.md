> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Phase 8D — resource handling and evidence (2026-12-14)

Baseline 2bb795268bf864bcb2a3004414d1563eb1329d18. CI [49276128610](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49276128610): Fabric, NeoForge, Windows codecs successful. Maintainer reports all requested 8C tests completed. No new raw decoder-runtime-check.txt supplied; actual local library build flags not independently verified here.

## MTE-05 / MTE-07
LocalPlayback previously queued refresh work without a queue bound; obsolete work could accumulate before the generation check. Use one worker and at most one waiting refresh, discard older queued refreshes on selection change, reject stale tasks before scanning, and check generation before publishing status. Limit intermediate per-pack status submissions to roughly ten per second, preserving final status. Current running conversion is not forcibly interrupted; existing timeout and cache limits remain. No eviction of potentially playing audio. Manual rapid-selection test and new CI pending; no claim that aggregate resource exhaustion, cache cleanup or cancellation is solved.

## Maintainer-approved exceptions to feature freeze
The maintainer explicitly requested client-only attenuation around audible note blocks/jukebox and a persistent compact gameplay HUD. Track these as separate changes with a new regression gate; no other features authorized. Keep 0.6.0-dev, private repository, complete existing FFmpeg package. No release.

## Remaining security gate
MTE-03 OS sandbox not implemented; MTE-04 native advisories and independently authenticated provenance still open, compatible package update deferred by maintainer. MTE-05/06/07/08 remain partial. No security certification or live adversarial network testing. Validate queue behavior on disposable copied tracks, switch selections repeatedly while preparing, verify latest selection wins and no freeze; then check import/deletion and shutdown. 
