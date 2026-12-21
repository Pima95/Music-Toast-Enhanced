> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Phase 8I — transport framing and shared import deadline (2026-12-15)

Baseline d0e6f21302a0875da64b342b129f90dca36e95fb. CI [49506426630](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49506426630) completed successfully for Fabric, NeoForge and Windows codecs. Latest supplied logs confirm history capacity 16 and ordinary shutdown; intermittent visual freeze/crash is not conclusively diagnosed. Keep renderer, all features, private repository, 0.6.0-dev, client-only and complete FFmpeg 8.1.2-1.5.14 unchanged.

## MTE-05/MTE-06
- Previous HTTP chunk parsing allocated a fresh 16 KiB body buffer for each chunk. At the maximum 65,536 chunks this could allocate 1 GiB cumulatively in buffers alone (not simultaneous retained memory). Reuse one buffer per chunked response; existing body limits and chunk count remain.
- Bound cumulative chunk-size line bytes to 8 MiB; retain the individual 1 KiB line and 8 KiB trailer caps. Reject HTTP/1.0 Transfer-Encoding, malformed trailer field names and trailer fields that would alter checked content/framing metadata. Ignore other trailer metadata; do not merge it into headers. Accept normal bounded extensions, length and close framing as before. Reject no-progress reads. This is a conservative media-specific HTTP subset, not a general RFC-complete HTTP implementation.
- Require valid UTF-8 for static M3U/M3U8, including ordinary UTF-8 BOM handling; legacy non-UTF-8 playlists may be rejected. No replacement-character interpretation of malformed bytes.
- Start the five-minute monotonic import deadline before manifest retrieval. Each transfer uses the earlier of remaining import time and sixty seconds. Check deadline before DNS, before and after each conversion, and before publication; classify elapsed transfer deadline/socket closure as TIMEOUT where detectable. No new request after expiry. This does not impose a hard end-to-end wall-clock guarantee: synchronous DNS, queued/running decoder and filesystem operations can overrun. No change to TLS trust, hostname checking, pinned public IPv4, no-redirect and no-proxy policy.

## Tests
Offline regression includes maximum legal 65,536 one-byte chunks, invalid HTTP/1.0 transfer coding, malformed and framing-sensitive trailers, aggregate framing over budget, malformed UTF-8, expired deadline before DNS and shared deadline arithmetic. Synthetic responses only; no external targets and no malicious native media. Previous chunk-count and 2,000 parser inputs remain. New CI pending at report creation. No real TLS fixture or OS containment implemented here.

## Maintainer retest
After pulling:
```powershell
.\gradlew.bat :fabric:musicHistoryTest :fabric:bundledCodecTest
.\gradlew.bat :fabric:runClient
```
Expect Shared import deadline and HTTP framing budget checks passed. Test one authorized direct HTTPS track and a normal UTF-8 static playlist if available. Use trusted copies; no need to test pathological servers manually. Report unexpected rejection or freeze with current logs. Continue monitoring stability. No need to retry Maven checksum comparison now.

## Remaining
MTE-03 OS-level containment and MTE-04 exact native advisory/provenance remain high/open; MTE-05/06 real TLS certificate/hostname fixture, DNS/decoder timing, stress; MTE-07 crash recovery; MTE-08 independent publisher verification. No penetration test or certification. All release gates unchanged.

References:
- https://www.rfc-editor.org/rfc/rfc9112.html
- https://www.rfc-editor.org/rfc/rfc9110.html
