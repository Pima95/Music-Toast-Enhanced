# Phase 8L — Windows native isolation feasibility and boundary probe (2026-12-15)

Baseline 5a68d5d128d438d1528c015b9d5faeeaaffe4c53. CI [49511953734](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49511953734) passed all four jobs. Linux x64 isolation step actually ran: [job log](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49511953734/job/152428723375) confirms separate network namespace, private file hidden, input and decoder read-only, output writable, packaged codec and cancellation recovery checks. No Linux PC required from maintainer.

## Windows prototype — not runtime integration
Added tools/windows-isolation/AppContainerProbe.cpp, a standalone development-only executable compiled by MSVC on a disposable Windows CI runner. No new native binary is embedded in the mod, no runtime download/installation, no PowerShell policy change or change to normal Windows playback. Only launches its own copied synthetic test executable, not FFmpeg or user-provided programs/media. A unique temporary AppContainer profile is created with zero requested capabilities, and deleted at exit. No existing profile is reused. A unique fixture directory is created, with explicit ACLs on the generated files only. Read/execute rights for the package SID on input and test executable; read/write and low integrity label for one output. A private sentinel has no package access. No changes to user files, global firewall, user accounts or host policy. Profile deletion and fixture cleanup are best effort; log any failure, never recurse into unknown contents.

Win32 CreateProcessW uses STARTUPINFOEX with SECURITY_CAPABILITIES and JOB_LIST, suspended creation, no inherited handles and a minimal environment. Job requests one active process, 768 MiB committed-memory limits and kill-on-last-handle-close; the child is verified to have the expected AppContainer SID, low integrity, no capability SIDs and job membership before resume. Test actual input read, input write denial, private file read denial, output write, and loopback access denial to a local listener verified reachable from ordinary parent. Requires WSAEACCES, not mere connection refusal. A second fixture checks job-close termination. This is a feasibility test, not yet evidence for FFmpeg itself or every Windows version. Job memory limit configuration is tested through API acceptance, not by stressing the cap. No test against external network endpoints. The regular AppContainer can still access permitted system resources; no claim of LPAC, perfect isolation or total CPU/disk limits. Windows CI may reject AppContainer or nested job creation; failure must remain visible and be investigated. No test skip or policy weakening.

## Integration still required
Before enabling in Minecraft: validate this probe on Windows, design a trusted signed/hashed helper build and packaging path, pass only generated files and verified native libraries, preserve bounded stderr and process exit codes without broad handle inheritance, test real MP3/MP4/MOV/OGG conversions and process cancellation, confirm cleanup and fail-closed behavior, and validate on supported Windows clients. Do not mark MTE-03 closed. macOS remains open. Compatibility mode and FFmpeg package unchanged.

References:
- https://learn.microsoft.com/en-us/windows/win32/secauthz/implementing-an-appcontainer
- https://learn.microsoft.com/en-us/windows/win32/api/processthreadsapi/nf-processthreadsapi-updateprocthreadattribute
- https://learn.microsoft.com/en-us/windows/win32/procthread/job-objects
- https://learn.microsoft.com/en-us/windows/win32/secauthz/mandatory-integrity-control
- https://learn.microsoft.com/en-us/windows/win32/fileio/file-security-and-access-rights

CI pending at report creation. No release or version change. No local maintainer test needed for the development-only probe yet.

## Follow-up — first CI result and bootstrap environment fix

CI [49513644185](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49513644185): Fabric, NeoForge, Windows codecs and Linux isolation succeeded; native Windows fixture compiled but [failed](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49513644185/job/152434579958) at CreateProcessW with Win32 203 (ERROR_ENVVAR_NOT_FOUND). No AppContainer child or restriction checks verified in that run. Do not mark the gate complete.

The original explicit environment contained only SystemRoot/WINDIR. Microsoft documents profile-local LOCALAPPDATA and redirected TEMP/TMP; Chromium's Windows sandbox implementation retains LOCALAPPDATA for AppContainer creation along with normal system bootstrap entries. Updated the probe to build a sorted, explicit environment from LOCALAPPDATA, TEMP/TMP and trusted system directory values. Windows is expected to redirect the profile variables during creation. No parent environment wholesale inheritance, no change to global settings, no expansion of filesystem ACLs or capabilities. A synthetic parent-only marker must be absent in the child. This is a targeted hypothesis for error 203, not proof of cause until CI succeeds. The test still checks token, job, file and loopback restrictions and fails rather than weakening them.

Additional references:
- https://learn.microsoft.com/en-us/windows/win32/secauthz/implementing-an-appcontainer
- https://chromium.googlesource.com/chromium/src/+/refs/heads/main/sandbox/win/src/broker_services.cc
- https://learn.microsoft.com/en-us/windows/win32/api/processthreadsapi/nf-processthreadsapi-createprocessw

New CI pending; still development-only, not a packaged FFmpeg launcher.

## Follow-up — process creation succeeds, bounded loopback diagnostics

CI [49514340951](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49514340951): four ordinary/Linux jobs passed. The [Windows probe](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49514340951/job/152436951036) compiled and passed CreateProcessW, token/job checks and ResumeThread (the failure was the later 15-second wait). Error 203 did not recur. No completed child/loopback evidence in this run. A blocking connect is a plausible cause, not proven.

Use nonblocking Winsock connect/select/SO_ERROR with a three-second bound, checkpoint each stage via the existing authorized output file, and report it if the child times out. Verify the same listener before and after the child and drain the positive control's accepted socket. Require no unexpected incoming connection; keep explicit WSAEACCES as the required successful network-policy result. If the OS silently drops the connection, record a bounded negative observation, run the independent job-close check, but fail the strict network-policy gate rather than conflating timeout with explicit denial. Other Winsock errors remain failures. No firewall/ACL/capability changes. Reference: https://learn.microsoft.com/en-us/windows/win32/api/winsock2/nf-winsock2-select . New CI pending.

## Follow-up — filesystem boundary confirmed; job lifetime and network evidence

CI [49522090758](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49522090758) passed four ordinary/Linux jobs. [Windows prototype log](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49522090758/job/152463973466) confirms actual zero-capability low-integrity AppContainer, expected SID and job membership, denied input write and private sentinel read, writable authorized output, absent parent marker. Network result -2: no completion in three seconds and no incoming connection, with positive controls passing. The second child signaled termination after job close but test rejected its exit code. This is not a demonstrated job enforcement failure; the test's nonzero exit-code assumption was unsupported.

New probe checks the hold child has actually reached its 60-second sleep using a dedicated authorized marker file, is alive immediately before closing the non-inherited last job handle, terminates within five seconds and has not reached the normal completion marker. Records exit code without imposing an undocumented nonzero value. Reads back configured process-count and memory limits before close; no memory stress test yet.

The prototype network test now adds a read-only system FirewallAPI.dll query (NetworkIsolationGetAppContainerConfig) before and after the child, rejecting the fixture SID if it is in the loopback exemption list. Does not change exemptions or firewall settings. Microsoft documents network packet drops from missing AppContainer capabilities; a WSAEACCES result is not the only possible observation. For this **development-only fixture** accept explicit WSAEACCES, or a bounded timeout together with both successful positive controls, no incoming child connection, verified zero-capability token and two successful no-exemption queries. Other errors and unexpected connections fail. Report timeout as a negative observation and explicitly mark WSAEACCES not observed, never claim an explicit OS refusal. This replaces the earlier strict WSAEACCES-only fixture criterion with additional independent OS configuration evidence. It does NOT prove arbitrary Internet/LAN/IPv6/UDP restrictions, and does NOT close the runtime isolation/release gate. Those tests and real FFmpeg integration remain required. New CI pending.

References: https://learn.microsoft.com/en-us/windows/win32/api/netfw/nf-netfw-networkisolationgetappcontainerconfig ; https://learn.microsoft.com/en-us/windows/security/operating-system-security/network-security/windows-firewall/troubleshooting-uwp-firewall ; https://learn.microsoft.com/en-us/windows/win32/procthread/job-objects
