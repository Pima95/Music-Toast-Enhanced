# Maintainer Windows x64 test (development only)

Use a normal, non-administrator PowerShell in the existing repository. Do not disable Defender, SmartScreen, firewall, AppContainer or execution policy. If Windows blocks the unsigned candidate, report the exact warning and stop. No production installer or automatic download.

Verified PCM-only private candidate from [run 50254423293](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50254423293), [artifact 17207109641](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50254423293/artifacts/17207109641). The candidate job succeeded on both loaders with the exact packaged decoder. Artifact expires 2026-12-25 08:12 UTC. The [candidate log](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50254423293/job/154997354082) reports SHA-256 `bf74bdd5bb71af4ceec527b507e0c5e10b37cf4dc720caf955b9b33aaf385185`. This is the exact unsigned development binary, not a publisher signature. Only use the artifact from this repository and compare hash. The preceding 2026-12-15/16 local tests used the older candidate; that binary still understands PCM but also accepts the now-unused Vorbis request.

1. `git pull --ff-only origin main` (stop if local changes prevent update).
2. Download ZIP using the private artifact link and extract **MteDecoderBroker.exe** into `build/windows-isolation/` in this repository. Do not execute it manually. Keep other downloads separate.
3. Run the following in PowerShell with Java 21 already configured:

```powershell
$expected = 'bf74bdd5bb71af4ceec527b507e0c5e10b37cf4dc720caf955b9b33aaf385185'
$helper = Get-Item -LiteralPath 'build/windows-isolation/MteDecoderBroker.exe'
if ((Get-FileHash -LiteralPath $helper.FullName -Algorithm SHA256).Hash.ToLowerInvariant() -ne $expected) { throw 'Unexpected helper hash; STOP' }
.\gradlew.bat :fabric:windowsIsolationRuntimeTest -PwindowsHelperCandidate=true "-PwindowsHelperExpectedSha256=$expected" --no-daemon 2>&1 | Tee-Object -FilePath 'security-windows-local.txt'
if ($LASTEXITCODE -ne 0) { throw 'Isolation test failed; send the log without changing system security' }
```

Send security-windows-local.txt. Synthetic PCM codec, wrong-helper-hash rejection, offline import, cancellation, recovery and temporary Java session tests; no personal audio required. Running the task does not change default sandbox mode or start Minecraft. In-game verification is separate and will require an explicit development configuration; do not activate any machine-wide Java option. Do not run windowsIsolationForcedExitTest locally: it intentionally preserves crash residue on disposable CI runners.

## Maintainer result — 2026-12-15

The maintainer supplied `security-windows-local.txt`, a successful Fabric windowsIsolationRuntimeTest, BUILD SUCCESSFUL in 57s. All five archive baselines verified; bundled Windows FFmpeg 8.1.2; invalid media and wrong helper hash refused; MP3/MP4/MOV/ZIP MOV/imported OGG passed, native OGG/ZIP OGG/WAV snapshots byte-identical; known Vorbis re-encode assertion recovered using PCM; temporary conversion cleanup, cancellation and recovery passed. This is the maintainer's reported local test, not independently reproduced on their computer; no actual game or native crash test in that log. The log does not print the helper digest itself; expected-hash comparison is part of the prescribed Gradle invocation. No personal paths or raw log uploaded to the repository.

## Isolated game session on Fabric

The second synthetic run passed in 2m55s. Both existing game logs show the requested mode and vanilla music only. No need to repeat the synthetic run or graphics checks. Download and extract the updated candidate above into the same Windows x64 checkout, replacing only the previous development helper. The runClient task verifies its exact hash. In a normal PowerShell on main with Java 21, run the following block.

```powershell
if ((git branch --show-current) -ne 'main') { throw 'Use the existing main checkout' }
git pull --ff-only origin main
if ($LASTEXITCODE -ne 0) { throw 'Update failed. Stop here.' }
$expected = 'bf74bdd5bb71af4ceec527b507e0c5e10b37cf4dc720caf955b9b33aaf385185'
.\gradlew.bat :fabric:runClient "-PwindowsGameIsolationSha256=$expected" --no-daemon
```

This opt-in Fabric development task checks the broker hash before launching the client. If the file is absent, blocked or mismatched, stop and report the error. Leave system protections enabled. The ordinary client configuration remains unchanged.

1. Select a small personal music pack with a trusted MP3 or MP4 containing audio. Wait for playback and change tracks. Vanilla music and native Vorbis/PCM alone do not exercise conversion.
2. Import one previously trusted direct HTTPS audio link. Wait for the success message, enable the imported WAV and play it. Include a compatible previously imported OGG if available, seek and change tracks. Note any delay, interruption or error. Close the game normally and check for a new FFmpeg 0x40000015 event.
3. In the same checkout, share only the matching messages below and the playback result. Omit personal paths, track names, links and unrelated log lines.

```powershell
Select-String -LiteralPath 'fabric/run/logs/latest.log' -Pattern 'Requested decoder isolation mode:|Local music prepared: format=|Music URL import (completed|failed)' | ForEach-Object { $_.Line }
```

Look for `windows-appcontainer`, a local `method=FFmpeg (Windows AppContainer requested), PCM` and `Music URL import completed` from the same run. The completion line is emitted after successful import publication. Previously imported OGG can subsequently play as native Vorbis. New imports are validated PCM WAV and should subsequently play as native PCM. The previously pinned broker supports the same PCM interface; the new source rejects requests for Vorbis encoding. Startup configuration alone does not demonstrate conversion or certify the OS boundary.
