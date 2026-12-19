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

## CI 49780489811 — inventory evidence and candidate policy

[CI](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49780489811) eight of nine jobs passed; ARM64 Linux capability and codec compatibility succeeded before mandatory namespace isolation failed (RTM_NEWADDR EPERM). Downloaded and inspected both inventory artifacts [Fabric](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49780489811/artifacts/16991195817) and [NeoForge](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/49780489811/artifacts/16991420411). Their decoder-inventory.tsv files are byte-identical: 41,192 bytes, 241 lines (header, five archives, 235 member rows all with SHA-256), SHA-256 e57011a25cb78a241b6c9d1b16692bd77a7427b4eaedc480a0e0c6d48184de0a. Inspected capability text for all five native platforms from the same run (Windows artifact 16990895971, macOS Intel 16991295860, macOS ARM64 16989966905, Linux ARM64 16990170708, Linux x64 in inventory artifacts). Parsed registered decoder rows: Linux x64 539, Linux ARM64 530, Windows x64 530, macOS Intel and ARM64 526 each. All contain adpcm_adx, mace6, hevc and tdsc; presence is not runtime reachability or proof of vulnerable patch state. Build flags include openssl, libxml2, libopus, libvpx, libwebp, libaom, libsvtav1, etc.; exact third-party source versions remain unresolved.

New test-only candidate audio decoder allowlist uses documented codec_whitelist input option (https://ffmpeg.org/ffmpeg-codecs.html). Checks nine generated audio fixtures (MP3, AAC, ALAC/M4A, FLAC, Opus, PCM WAV, AIFF, WMA, AAC/Matroska), mixed MPEG-4 video/AAC audio MP4 with ignored video, PCM output format and duration; ordinary ADPCM WAV positive control, explicit policy denial of same valid file, recovery without policy. All fixture encoders were present in the inspected five reports. Tests run on verified native packaged executable, trusted synthetic inputs, bounded diagnostics/output/time. Exploratory commands on the assistant's system FFmpeg 7.1.5 succeeded for the nine audio cases and mixed video; this is not evidence for the packaged 8.1.2 tests, which are pending. Candidate intentionally omits ADPCM and legacy codecs, so is NOT enabled in the mod, Windows broker or macOS integration. No change to full archive, gameplay or fallback. Need assess compatibility and probe/demuxer exposure before proposing rollout; even explicit decoder allowlisting cannot patch container parser vulnerabilities. Release gates remain open.

## CI 50117412080 — candidate codec policy confirmed, not enabled

[Run](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50117412080): eight of nine jobs succeeded; candidate codec policy tests succeeded on all five native architectures (including ARM64 before the independent namespace failure). Nine valid audio fixtures and mixed MP4 succeeded; video decoder refusal during probing was observed; ADPCM positive control, explicit refusal and recovery succeeded. This is strong evidence for the tested cases, not exhaustive compatibility or a patch for parser vulnerabilities. Do not enable by default without a compatibility decision: ADPCM and other omitted codecs are currently valid media. Full package unchanged.

New runtime post-conversion validation: reuse the existing bounded whole-file Ogg page/CRC/serial/sequence/packet/EOS validator, require normalized stereo 44.1 kHz Vorbis; validate RIFF structure directly, 16-bit signed stereo 44.1 kHz PCM, exact chunk sizes and EOF, bounded ancillary chunks before data, no trailing payload, and read PCM with bounded memory. Check request deadline/cancellation during validation. No Java sound parser before this gate. Tests use actual generated output on all existing codec smoke/runtime jobs, reject modified CRC, truncated data, trailing bytes, non-PCM encoding and cancelled/expired validation. Pending CI: stricter output policy may reject unusual output from an explicitly overridden external decoder; no change to native source eligibility. This is structural output validation, not full Vorbis bitstream validation or an independent security boundary. Existing decoder selection and package unchanged.

## CI 50147912106 — normalized output gate verified

[Run](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50147912106) eight of nine jobs passed. Actual normalized OGG/PCM accepted, CRC corruption/truncation/trailing bytes/wrong encoding and cancellation/deadline refused on all five architectures, Windows isolated probe and conversion-only candidate (both loaders), and Linux x64 isolated conversion. ARM64 compatibility and validation passed before the independent namespace failure. No change to full FFmpeg archive or prospective codec allowlist default.

## Recipe and binary evidence

On 2026-12-18 we compared the [JavaCPP Presets release POM](https://github.com/bytedeco/javacpp-presets/blob/d57d8a28635211e174df378611cb1952f751c943/ffmpeg/pom.xml) and [build recipe](https://github.com/bytedeco/javacpp-presets/blob/d57d8a28635211e174df378611cb1952f751c943/ffmpeg/cppbuild.sh) at tag 1.5.14 with [run 50249870378](https://github.com/Pima95/Music-Toast-Enhanced/actions/runs/50249870378). The POM selects 8.1.2-1.5.14 and the script downloads the upstream FFmpeg 8.1.2 tarball. All five packaged executables report FFmpeg 8.1.2. The following versions describe recipe inputs. The logs confirm configure switches only. Independent binary build provenance and exact linked versions still need verification.

| Components | Recipe versions in the same order | Observed switches |
| --- | --- | --- |
| LAME, Speex, Opus | 3.100, 1.2.1, 1.3.1 | libmp3lame, libspeex and libopus on all five |
| OpenCORE AMR, VisualOn AMR-WB encoder | 0.1.6, 0.1.3 | libopencore-amrnb, libopencore-amrwb and libvo-amrwbenc on all five |
| zlib, OpenSSL, libxml2, SRT | 1.3.2, 3.5.7, 2.9.12, 1.5.6 | zlib, openssl, libxml2 and libsrt on all five |
| FreeType, HarfBuzz, WebP, zimg | 2.14.3, 14.3.0, 1.6.0, 3.0.6 | libfreetype, libharfbuzz, libwebp and libzimg on all five |
| OpenH264, libvpx, AOM, SVT-AV1 | 2.6.0, 1.16.0, 3.14.1, 4.2.0 | libopenh264, libvpx, libaom and libsvtav1 on all five |
| Media SDK dispatcher | 1.35.1 | libmfx on Windows x64 and Linux x64 |

The recipe applies [configure changes](https://github.com/bytedeco/javacpp-presets/blob/d57d8a28635211e174df378611cb1952f751c943/ffmpeg/ffmpeg.patch), [Vulkan changes](https://github.com/bytedeco/javacpp-presets/blob/d57d8a28635211e174df378611cb1952f751c943/ffmpeg/ffmpeg-vulkan.patch), a [V4L2 request patch](https://github.com/bytedeco/javacpp-presets/blob/d57d8a28635211e174df378611cb1952f751c943/ffmpeg/ffmpeg-v4l2-request-20847-ffmpeg-8.1.patch), a [macOS configure patch](https://github.com/bytedeco/javacpp-presets/blob/d57d8a28635211e174df378611cb1952f751c943/ffmpeg/ffmpeg-macosx.patch) and inline edits including H.264 and MediaCodec. The inspected patch file lists show no direct changes to the MOV or Matroska demuxers or the ADX or MACE decoders. This evidence does not establish whether an advisory applies to a binary. Keep MTE-04 open pending per-classifier provenance, patch mapping, platform libraries and independent source verification. No change to archives, pins, capabilities or runtime policy.

## 2026-12-19 — additional advisory triage

The maintainer reports successful in-game checks of the PCM conversion revision. This does not establish native vulnerability remediation. Keep the existing five archive pins and isolation policy unchanged until a replacement is verified.

| Advisory | Preliminary applicability |
| --- | --- |
| [CVE-2026-125064](https://security.snyk.io/vuln/SNYK-ALPINE324-FFMPEG-23321516) | G.726 audio decoder: prioritize checking allowed containers and exact upstream fix. |
| [CVE-2026-66041](https://nvd.nist.gov/vuln/detail/CVE-2026-66041) | vf_quirc subtitle filter: not an intended audio conversion operation; build presence and reachability not established. |
| [CVE-2026-154767](https://www.openadvisories.org/vuln/CVE-2026-154767) | v210 video decoder: conditional exposure, not intended output; probing remains relevant. |
| [CVE-2026-154763](https://www.openadvisories.org/vuln/CVE-2026-154763) | Dirac video decoder: review probing and input bounds. |
| [CVE-2026-154766](https://www.openadvisories.org/vuln/CVE-2026-154766) | DCA encoder: PCM output reduces expected exposure; verify all invocation paths. |

The December 17 disclosures identify 8.1.4 as a fixed upstream release for the three listed CVE-2026-15476x entries. This is not a complete scan or proof that 8.1.4 fixes every outstanding issue. Official reference: https://ffmpeg.org/security.html. No new classifier availability or binary patch provenance established in this pass.

Next gates: map upstream fixes to candidate source, verify all five platform artifacts and corresponding source/licenses, compare registered capabilities and linked libraries, rerun codec and isolation regressions before changing pins. Evaluate an audio-focused build or expanded candidate codec policy separately; do not silently remove supported formats. No runtime changes or new test execution in this documentation-only pass. MTE-04 remains open.
