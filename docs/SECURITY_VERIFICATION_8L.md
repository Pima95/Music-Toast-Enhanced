# Phase 8L — initial Linux OS isolation (2026-12-15)

Baseline e889bab10dedcdf8ace8ed01ba8012cf98c134b3. CI [49510186424](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49510186424) passed all three jobs. Maintainer reports phase 8K works.

## Linux
An explicit JVM property `-Dmusictoastenhanced.decoderIsolation=linux-bwrap` requires the system-installed /usr/bin/bwrap and packaged decoder, with strict user/PID/network/IPC/UTS namespaces, no capabilities, nested user namespaces disabled, new session and parent-death handling. Mount system library directories and optional loader cache read-only; packaged decoder directory read-only; only one copied input read-only and one pre-created output writable; no host home, game directory, other session files or host /proc mount. Fresh proc and minimal dev, temporary filesystem limited to 16 MiB, sanitized environment inside. No shell for production decoder. Do not retry unisolated on errors. No auto-install, sudo or host policy changes during gameplay. External FFmpeg override rejected in strict mode. Compatibility mode remains the default on all platforms until validation and approval, and is NOT an OS sandbox. A filesystem namespace is not a complete syscall filter, aggregate memory/CPU limit or proof against kernel vulnerabilities; system library contents remain readable. The 16 MiB limit is only /tmp, not total memory. Linux distributions with other runtime layouts or blocked user namespaces may reject conversions.

## Other platforms
Windows needs an actual AppContainer launcher with no network capability, narrowly scoped file access and a Job Object for process lifetime/resource controls; Java ProcessBuilder does not implement these guarantees. macOS requires a supported signed sandboxed helper/service design; launching a normal child from an unsandboxed Java process does not apply App Sandbox. Neither has been implemented or tested here. Avoid deprecated sandbox mechanisms or broad ACL/firewall changes. MTE-03 high finding remains open; no release.

## Tests
Explicit `./gradlew :fabric:decoderIsolationTest :fabric:bundledCodecTest -PdecoderIsolation=linux-bwrap` on Linux. Disposable shell fixture checks separate network namespace, input read-only, decoder read-only, sibling file hidden, output writable. Actual packaged codec smoke uses same wrapper. No network request or personal files. Dedicated CI job installs Bubblewrap on its disposable Linux runner; capability check may skip the isolation tests with explicit NOT VERIFIED warning if user namespaces are unavailable; green job alone does not count as isolation success. No changes to host namespace policy. Linux ARM64 and differing distributions still need actual validation. Windows and macOS not covered.

Sources:
- https://manpages.ubuntu.com/manpages/noble/man1/bwrap.1.html
- https://learn.microsoft.com/en-us/windows/win32/secauthz/appcontainer-isolation
- https://developer.apple.com/documentation/xcode/embedding-a-helper-tool-in-a-sandboxed-app

## Local retest
On Windows use ordinary musicHistoryTest and bundledCodecTest as before; no Bubblewrap or Windows security modifications. No new UI, FFmpeg package, history or version changes. Phase 8M dependency review and 8N audit remain; isolation work not complete on all platforms.

## Additional architecture baseline (2026-12-15)

Windows x64 live cancellation and conversion-only candidate passed CI 49588166817; see SECURITY_VERIFICATION_8L_WINDOWS.md. Added native packaged codec + history/transport/session regressions for both loaders on macOS Intel (macos-15-intel), macOS Apple Silicon (macos-15), Linux ARM64 (ubuntu-24.04-arm), using GitHub-hosted private repository runner labels documented at https://docs.github.com/en/actions/reference/runners/github-hosted-runners . Require expected machine and bundled platform, reject wrong architecture or unsupported skipped task; no external decoder fallback. Compatibility baseline only: not App Sandbox, not Linux ARM64 namespace verification, not gameplay. New jobs pending; hosted runner capacity/quota, required libraries and actual native package compatibility may block tests. Standard private-runner usage consumes included minutes and can incur account charges. No change to package content or default sandbox mode. macOS sandbox design and final packaging remain open.
