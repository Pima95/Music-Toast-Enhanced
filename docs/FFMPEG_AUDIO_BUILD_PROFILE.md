# Audio-focused FFmpeg candidate (MTE-04)

Status: proposed, not shipped or tested. Existing verified archives remain unchanged.

## Candidate configuration

Start from an upstream security-fixed release with verified source provenance. Use an LGPL-compatible configuration without GPL/nonfree options, disable autodetection and network, disable devices and hardware acceleration, disable ffplay and ffprobe. Retain the ffmpeg CLI, avformat, avcodec, avfilter, avutil and swresample. Start with --disable-everything and explicitly enable required components. Verify the resulting configuration rather than assuming these switches alone guarantee isolation.

Required demuxers: ogg, mp3, wav, mov, aac, flac, aiff, asf, matroska.
Required output: wav muxer, pcm_s16le encoder, file protocol.
Candidate audio decoders: vorbis, opus, mp3, mp3float, aac, aac_latm, flac, alac, wmav1, wmav2, wmapro, wmalossless, wmavoice, relevant PCM and ADPCM variants. This list is a starting point, not a complete compatibility contract. Include parsers and automatic audio conversion filters required by the CLI (including aformat, anull, aresample, atrim). Verify actual configure dependencies.
Do not enable video decoders merely because a container can carry video; test audio extraction from mixed-stream files with video decoding disabled. Do not silently drop previously accepted audio codecs: compare the baseline and candidate, explicitly review any lost capabilities.

## Release gates

- Confirm exact upstream fixes and source/archive provenance; record linked library versions and applicable advisories. Do not infer fixes from a version string alone.
- Build and verify all five existing platform classifiers, with corresponding source, build instructions and license notices.
- Compare version/buildconf/decoders/encoders/demuxers/muxers/protocols/filters/hwaccels inventories with existing DecoderCapabilities reports.
- Test each accepted extension, multiple codecs per container, mixed video/audio, malformed and truncated inputs, cancellation, limits, and Windows/Linux isolation. Verify PCM output and native Ogg/WAV bypass.
- Measure compressed package size and conversion performance against the existing release.
- Update archive pins only after the above checks pass; retain rollback to the current verified package.

No candidate binaries have been built in this pass. No changes to runtime format policy, sandbox, or existing archive hashes. MTE-04 remains open.
