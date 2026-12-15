# Maintainer Windows x64 test (development only)

Use a normal, non-administrator PowerShell in the existing repository. Do not disable Defender, SmartScreen, firewall, AppContainer or execution policy. If Windows blocks the unsigned candidate, report the exact warning and stop. No production installer or automatic download.

Verified private candidate from [run 49614219213](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49614219213), [artifact 16915686315](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49614219213/artifacts/16915686315). The candidate job succeeded independently of the ARM64 Linux failure. Artifact expires 2026-12-22 18:25 UTC. The [candidate log](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49614219213/job/152791576562) reports SHA-256 `66ebbd9f981cc345398f740af089b66f5aa2ac99159d60855fe9dc248b1835e1`. This is the exact unsigned development binary, not a publisher signature. Only use the private artifact from this repository and compare hash.

1. `git pull --ff-only origin main` (stop if local changes prevent update).
2. Download ZIP using the private artifact link and extract **MteDecoderBroker.exe** into `build/windows-isolation/` in this repository. Do not execute it manually. Keep other downloads separate.
3. Run the following in PowerShell with Java 21 already configured:

```powershell
$expected = '66ebbd9f981cc345398f740af089b66f5aa2ac99159d60855fe9dc248b1835e1'
$helper = Get-Item -LiteralPath 'build/windows-isolation/MteDecoderBroker.exe'
if ((Get-FileHash -LiteralPath $helper.FullName -Algorithm SHA256).Hash.ToLowerInvariant() -ne $expected) { throw 'Unexpected helper hash; STOP' }
.\gradlew.bat :fabric:windowsIsolationRuntimeTest -PwindowsHelperCandidate=true "-PwindowsHelperExpectedSha256=$expected" --no-daemon 2>&1 | Tee-Object -FilePath 'security-windows-local.txt'
if ($LASTEXITCODE -ne 0) { throw 'Isolation test failed; send the log without changing system security' }
```

Send security-windows-local.txt. Synthetic codec, wrong-helper-hash rejection, cancellation, recovery and temporary Java session tests; no personal audio required. Running the task does not change default sandbox mode or start Minecraft. In-game verification is separate and will require an explicit development configuration; do not activate any machine-wide Java option. Do not run windowsIsolationForcedExitTest locally: it intentionally preserves crash residue on disposable CI runners.
