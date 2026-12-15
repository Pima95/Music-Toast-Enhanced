# Visual freeze triage — 2026-12-15

Baseline 98b043644e4a03799b4b4c01de158b8234fee93f. Maintainer reports game froze during phase 8G validation. Two supplied compressed logs describe the same Fabric 1.21.6 session, Java 21.0.13.1+2-LTS Adoptium. At 09:24:47 vanilla menu music started, and five Next selections completed between 09:25:25 and 09:25:34. Stopping logged at 09:25:44. No fatal Java exception, repeated Dynamic Transforms UBO growth, local preparation or FFmpeg conversion observed in these logs; no GPU/driver identification or thread dump. Time of visual freeze unknown. Unlike the prior incident, this log shows no world entry. Not proof that FFmpeg, controls or GPU caused the freeze. Security report and prior CI passed independently of gameplay.

Changes: skip fully offscreen compact rendering and redundant outer pose stack; clip marquee scissor to viewport; do not calculate control state when buttons are hidden; merge adjacent identical glyph rows with identical color, preserving pixels; fix misleading compact layout log. Add `-Dmusictoastenhanced.disableTitleToast=true` to isolate title overlay alone while retaining ordinary vanilla transient notification and all audio/security behavior. Existing general diagnostic switch retained. No functional UI change intended. These are preventive rendering reductions, not a confirmed root cause or performance benchmark.

Mojang documents MC-295947 for Intel Gen11 and a rendering hotfix in 1.21.8: https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-8 . Hardware unconfirmed; do not assume same bug. Keep 1.21.6 and do not port without approval. Use disposable profiles/worlds for vanilla comparisons.

## Reproduction on Windows
1. Pull, run Fabric musicHistoryTest and bundledCodecTest; run decoderPublisherCheck instead of blocked PowerShell script. Check actual TSV statuses.
2. Run Fabric client normally; reproduce repeated Next and hover, leave menu idle several minutes. Verify Prev/Pause and animation. Then check ordinary gameplay. If visual freeze recurs, capture thread dump while still frozen from another PowerShell terminal: `& "$env:JAVA_HOME\\bin\\jcmd.exe" -l`; identify the actual Minecraft game JVM, not Gradle daemon; `& "$env:JAVA_HOME\\bin\\jcmd.exe" <PID> Thread.print -l > freeze-threads.txt` (replace PID). If attach fails, note error. Capture latest.log, GPU/driver via Task Manager or dxdiag and Reliability Monitor (perfmon /rel). Redact personal paths if desired. Don't force kill a live real world solely for testing.
3. Isolate title overlay temporarily via JVM flag above; alternatively set Toast menu OFF in settings, but other rendering paths remain. Compare native-only 1.21.6 and 1.21.8 profiles on the same hardware if necessary. No global execution policy or graphics-driver timeout changes.
4. Recheck normal decoder shutdown with copied music after the freeze is resolved. No release, no native isolation claim, FFmpeg unchanged.

## Maintainer retest

2026-12-15: maintainer reports no freeze after the corrective rendering commit 6e7a57dd194ceebec77450c7b20999b7a6b18f69. CI 49502571101 passed all three jobs. This confirms the reported retest, not the underlying cause or long-session stability. Continue security work; retain diagnostic switches.
