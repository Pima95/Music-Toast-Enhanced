> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Phase 8E — transport and decoder resource checks (2026-12-14)

Baseline d8fcf54a7c43879fb1219a860f3adb570fede4af. Previous CI 49332128758 succeeded for Fabric, NeoForge and Windows codecs; maintainer screenshots confirm compact toast/advancement drawing, with layout defects corrected in baseline. Prior security CI 49327123557 succeeded. Keep complete FFmpeg 8.1.2-1.5.14, 0.6.0-dev, client-only, private repository and release hold.

## Findings and changes

- MTE-05/MTE-06: Socket read timeout is per operation, and previous elapsed checks could not interrupt an ongoing TLS handshake or read. Arm one scheduled close of underlying TCP socket at the existing 60-second monotonic deadline; cancel scheduled task on completion, remove canceled tasks from scheduler queue. Retain per-operation timeouts, certificate/hostname checks, checked IPv4 pinning, HTTPS-only policy and redirect refusal. DNS resolution itself remains synchronous and cannot be guaranteed to complete within the deadline. The watchdog is best effort under JVM/OS scheduling; not a real-time guarantee or a complete import deadline across all playlist members.
- Bound chunked HTTP framing to 65,536 nonempty chunks in addition to byte/time bounds. May reject unusually fragmented otherwise valid responses; normal media downloads remain supported.
- MTE-05/MTE-07: check decoder output type and size during existing 200ms process polling, not only after exit. Check cancellation while copying input; on failed/timed-out conversion attempt termination of visible descendants and parent, bounded wait with interrupted status restored. Existing ffmpeg output limit and final format validation retained. Process-tree enumeration and size sampling are best effort; transient growth between samples, detached children, native allocations, stale temporary files after crash and CPU/RAM quotas remain open. No sandbox or independent proof of native binary safety.
- New offline regressions use an isolated loopback socket pair to verify a blocked read is released by deadline and cancellation works; no production URL validation bypass, external targets or malicious media. A small synthetic HTTP response exceeds the chunk count. Fresh CI pending at report creation.

## Sources
- https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/net/Socket.html
- https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ScheduledThreadPoolExecutor.html

## Maintainer verification
JDK 21, PowerShell in repository root:
```powershell
git pull --ff-only origin main
.\gradlew.bat :fabric:musicHistoryTest :fabric:bundledCodecTest :neoforge:musicHistoryTest :neoforge:bundledCodecTest
.\gradlew.bat :fabric:runClient
```
Check normal authorized HTTPS import and playback, ZIP/local audio, invalid simple text file with media extension and shutdown. Test title top-left, gameplay top-right with one/two effect rows, multiple advancements, toggle master OFF and different GUI sizes. Use disposable copies, no malicious inputs or external systems under test. Report errors with latest.log and optionally decoder-runtime-check.txt. 

## Outstanding
MTE-03 OS-level isolation high/open; MTE-04 independently authenticated provenance, exact advisories and supported compatible updates high/open; MTE-05/06 further stress and actual TLS fixture tests; MTE-07 crash recovery and cache lifecycle; MTE-08 independent publisher verification and remaining supply-chain review. No gate marked fully closed; no release or change of version. No independent penetration test. 
