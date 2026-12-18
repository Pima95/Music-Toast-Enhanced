# FFmpeg conversion stability — 2026-12-18

Development only. The maintainer reported two Windows application crash records
for the extracted FFmpeg process, with identical STATUS_FATAL_APP_EXIT
(0x40000015), msvcrt.dll and offset. The second process started at 08:48:33
Europe/Rome. The event alone cannot establish the triggering media or a stack
trace. Earlier synthetic regression logs independently confirmed the native
experimental Vorbis encoder assertion `l != csub`. The old default build
ran a regression deliberately accepting that abort and then retrying PCM.

## Change

- Keep byte-preserving native OGG/Vorbis and eligible PCM WAV playback.
- All conversions, including forced local normalization and downloaded media,
  now request only stereo 44.1 kHz signed 16-bit PCM WAV. No Vorbis encoding or
  second conversion attempt. The new Windows broker source also refuses the
  old encoder mode. Its PCM argument contract remains compatible with the
  previous pinned development broker.
- Keep the strict post-conversion RIFF validation and all existing input,
  output, session, timeout and isolation bounds. Native snapshots can also
  accept the same strictly normalized stereo WAV layout with bounded LIST/JUNK
  ancillary chunks (for the older broker). Other noncanonical WAVs are converted.
- New single and playlist imports publish WAV only after successful full
  validation; existing registered OGG imports and their deletion fingerprints
  are unchanged. WAV records are subject to the same fingerprint and staging
  rules. Download/TLS/destination controls are unchanged. Even remote OGG must
  be normalized before it enters the playable local library.
- Native exit codes are printed in decimal and hexadecimal. The isolated
  Windows broker's reported child status is distinguished from its own exit.
  Fixed diagnostic categories replace raw FFmpeg stderr in the Java error
  and import logs. Raw URLs and untrusted stderr paths are not printed.
- Standalone, both-loader, Windows and macOS codec probes no longer invoke
  the experimental encoder to produce their OGG fixtures. The existing
  synthetic MP3 and a fixed, original 1.5-second sine encoded using libvorbis
  provide hashed input fixtures. Windows probes verify real PCM WAV output;
  macOS tests preserve the pipe and seekable-descriptor checks using PCM.
  Codec tests exercise legacy OGG, byte-identical native WAV, malformed
  output, cancellation, recovery, diagnostics, offline import publication
  and deletion, and cleanup when the second track in a playlist fails.
  The offline response fixtures exercise the real import pipeline but do
  not claim live HTTPS or game validation.

## Resource trade-off

PCM has no additional lossy encoding, but uses 176,400 bytes/s (about
10.1 MiB/minute) at the normalized stereo format. The existing 256 MiB
per-output limit therefore permits roughly 25 minutes for converted audio
(the 64 KiB margin also applies). The 256 MiB aggregate import and
1 GiB import storage/session playback cache limits remain unchanged.
Long compressed sources that previously fitted as Vorbis may now exceed
these limits. Native compatible OGG continues to use its original compressed
bytes; this is a deliberate development stability choice, not a new
release format guarantee. Do not silently truncate or increase quotas.
Revisit longer-track/large-library support before release if required.

## Verification

Standalone Java 21 tests with system FFmpeg 7.1.6 passed locally, including
the import, validation and diagnostics regressions. The selected executor
has the Java 21 compiler module but no javac launcher or ct.sym; local
compilation used source/target 21 via the compiler module.
[GitHub Actions 50254423293](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50254423293)
completed successfully on code commit `615706da9917388642a886930fda2380420280fd`.
All nine jobs passed: both loader builds, packaged Windows codecs, Windows
AppContainer probe and exact conversion-only candidate, mandatory Linux x64
and ARM64 isolation/conversions, and both macOS architectures with codec
and sandbox feasibility fixtures. Inspected logs confirm PCM conversion and
offline import regressions for both loaders, Windows wrong-helper-hash
rejection and native cancellation, and macOS explicit denied external-file
read plus pipe/seekable input and output checks. Native archives and hash
baselines are unchanged. No general security closure, package update or
release is implied by removal of one encoder path.

Further local evidence: downloaded the exact Linux x64 package from Maven
Central, checked its SHA-256 against the unchanged repository baseline, and
ran the shared MusicControllerTest (including TLS, archive, parser and session
limits), CodecSmokeTest and DecoderPolicyTest. All passed. A synthetic
26-minute MP3 reached the actual 256 MiB normalized output bound and was
rejected with no playable partial output. Twenty subsequent conversions of
the original hashed OGG fixture passed with no files left in the audio
session after each deletion. The host test did not require a live HTTPS
service or Minecraft.

Next, repeat the maintainer's explicit Windows gameplay test
with a local MP3, an existing OGG, a direct HTTPS audio link and a newly
imported WAV. Play, seek, change tracks, close and reopen the game.
Check the filtered gameplay log and verify that Windows does not record
another FFmpeg fatal exit. Use the [new verified conversion-only development broker](WINDOWS_LOCAL_ISOLATION_TEST.md) and its documented SHA-256. It rejects the removed encoder mode.
