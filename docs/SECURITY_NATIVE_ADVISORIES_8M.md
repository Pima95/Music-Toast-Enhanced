# Phase 8M — native component and advisory review (2026-12-16)

## Exact development baseline

The five SHA-256 pinned JavaCPP Presets archives remain org.bytedeco:ffmpeg:8.1.2-1.5.14, complete non-GPL classifiers. CI [49642480308](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49642480308) version logs on Windows x64, Linux x64/ARM64 and macOS x64/ARM64 agree on FFmpeg 8.1.2 and libavutil 60.26.102, libavcodec 62.28.102, libavformat 62.12.102, libavdevice 62.3.102, libavfilter 11.14.102, libswscale 9.5.102, libswresample 6.3.102. Reported version is not proof of exact patch state. Prior archive hash baseline is local/observed, not authenticated upstream provenance.

New decoderInventory records SHA-256 and observed uncompressed byte count for every member, not only archive hashes. Bounded member counts and total expanded size; no extraction required. New decoderCapabilities runs nine fixed information-only options on the verified bundled CLI on each actual native runner; report is saved privately as a CI artifact before ARM64 isolation test. Reports enumerate registered functionality and build flags, not proof of full transitive SBOM or exploit reachability. Third-party statically linked component versions and upstream patch verification still require recipe/source and binary review. New CI pending.

## Update availability

- Official FFmpeg release page https://ffmpeg.org/download.html lists 8.1.4 (2026-11-30), later than our 8.1.2, and 9.1 (2026-11-20).
- Maven Central https://central.sonatype.com/artifact/org.bytedeco/ffmpeg currently advertises 8.1.2-1.5.14. A matching newer five-classifier release was not established in this review. A newer upstream tarball is not a drop-in replacement of the complete verified package.
- Keep package unchanged per maintainer decision. Do not silently substitute unrelated binaries, remove components or accept new hashes. Upgrade evaluation and complete corresponding source/licensing remain release prerequisites.

## Initial advisory triage (non-exhaustive)

Sources: https://ffmpeg.org/security.html ; NVD records and distribution advisory https://errata.altlinux.org/ALT-PU-2026-23162 ; https://beta-errata.altlinux.org/ALT-PU-2026-20389 .

| Advisory | Component / concern | Project assessment |
| --- | --- | --- |
| [CVE-2026-52297](https://nvd.nist.gov/vuln/detail/CVE-2026-52297) | MOV parser, out-of-bounds read | Priority: MOV/MP4 explicitly accepted. Audio-only output does not exclude container parsing. Need exact fix/backport evidence. |
| [CVE-2026-107676](https://nvd.nist.gov/vuln/detail/CVE-2026-107676) | Metadata-related disclosure in remux/transcode | Matroska accepted; video output and metadata are removed but parser and probing may still process input. Exact reachability and patch status pending. |
| [CVE-2026-64835](https://nvd.nist.gov/vuln/detail/CVE-2026-64835) | ADX audio decoder out-of-bounds access | ADX/AAX not explicit standalone demuxers; decoder selection within allowed containers still needs analysis. Not marked unaffected. |
| [CVE-2026-66039](https://nvd.nist.gov/vuln/detail/CVE-2026-66039) | MACE6 audio decoder integer overflow | CAF not an allowed demuxer; MOV/AIFF codec selection still requires assessment. Not marked unaffected. |
| [CVE-2026-64831](https://nvd.nist.gov/vuln/detail/CVE-2026-64831) | Vulkan HEVC decoding overflow | Hardware acceleration disabled and video excluded from output. This reduces expected exposure; not evidence of patch or impossible probing. |
| [CVE-2026-65703](https://nvd.nist.gov/vuln/detail/CVE-2026-65703) | TDSC video decoder | AVI not an allowed demuxer; verify registered decoder and container selection; no claim of non-reachability. |
| [CVE-2026-64834](https://nvd.nist.gov/vuln/detail/CVE-2026-64834) | RTP/ASF infinite loop | RTP not explicitly permitted; local ASF permitted. No direct RTP input, bounded conversions; exact mapping still open. |
| [CVE-2026-107697](https://nvd.nist.gov/vuln/detail/CVE-2026-107697) | HLS security checks | HLS and remote protocols not allowed in converter; separate HTTPS importer forbids HLS. Reduced expected exposure, not patch evidence. |

The NVD search descriptions and distribution advisory summaries support this initial mapping; several individual NVD pages did not return readable full text during this review. Not a complete vulnerability scan. All rows remain open for patch applicability; do not treat sandboxing as a fix. Neither a fixed output stream map nor format_whitelist alone proves decoder non-reachability during probing. No exploit fixtures or untrusted media are required for these information probes. Continue review of actual capability reports, transitive versions, upstream commits/backports and secure update availability. MTE-03/MTE-04 and release gates remain open.
