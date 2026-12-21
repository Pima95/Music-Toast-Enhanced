> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Phase 8J — actual TLS handshake verification

Baseline c8f0fe8a3d48bc769f30c0dff1e3fceb8d454173; CI [49507577525](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49507577525) passed Fabric, NeoForge and Windows. Maintainer reports almost all local checks performed; individual outcomes not asserted.

## Changes and evidence
Extract the existing TLS handshake configuration into a package-local method. Production still uses the default JSSE socket factory after strict public IPv4 DNS selection, direct TCP connection on port 443, and now an explicit comparison of connected peer address and port. Retain HTTPS hostname identification, original hostname SNI, TLS 1.2/1.3 and no redirects/proxies. No global trust-store change, custom production trust manager, or test bypass exposed through configuration.

Actual JSSE loopback regression: generate a short-lived RSA test key/certificate with SAN using the current JDK's keytool. Use an isolated in-memory trust store containing only this certificate for positive tests and a separate standard trust context for untrusted tests. For TLS 1.2 and TLS 1.3, accept correct trusted hostname, reject wrong hostname even with trusted certificate, reject freshly generated certificate absent from default trust. Verify SNI and actual application-byte exchange in positive cases, no accepted application byte in negative cases. Bound socket waits and keytool lifetime, delete temporary fixture key store. Only test classes create local server sockets or use isolated trust settings. Address selection tests use byte arrays, mixed private/public rejected in either order, IPv6-only rejected, no DNS or external connections.

Tests are included in musicHistoryTest for both loaders. New CI pending. This tests real certificate/hostname behavior and the same production handshake helper, not a live production download through public DNS; no claim of certificate revocation, every platform's trust configuration, DNS resolver hard deadline, or OS sandbox. MTE-06 further parser/stress review remains, MTE-03/04 high open, MTE-07/08 partial.

References: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/javax/net/ssl/SSLParameters.html and https://docs.oracle.com/en/java/javase/21/docs/specs/man/keytool.html

Maintainer: no certificate installation or Windows changes. After pulling run :fabric:musicHistoryTest if desired; expect TLS 1.2/1.3 certificate, hostname, SNI and address policy checks passed. Ordinary authorized HTTPS playback/import remains the only game-side test for this increment. Existing freeze investigation remains open. FFmpeg, 16-track history, UI, 0.6.0-dev and private release hold unchanged.
