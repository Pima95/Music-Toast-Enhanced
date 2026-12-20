#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
base=common/src/main/java/io/github/pima95/musictoastenhanced
javac --release 21 -d "$tmp" \
    "$base/music/LocalTrackLibrary.java" "$base/audio/OggVorbisDuration.java" \
    "$base/audio/BundledFfmpeg.java" "$base/audio/AudioSession.java" \
    "$base/audio/NativeAudioFormat.java" "$base/audio/DecoderIsolation.java" \
    "$base/audio/FfmpegDecoder.java" "$base/audio/DecoderDiagnostics.java" \
    "$base/music/DirectMediaImport.java" "$base/music/ImportedMedia.java" "$base/music/ImportStage.java" "$base/music/SafeMediaUrl.java" \
    tools/DecodedOutputTest.java tools/OfflineImportTest.java tools/DecoderTestProcess.java tools/CodecSmokeTest.java
ffmpeg="$(command -v ffmpeg)"
ffmpeg="$(cd "$(dirname "$ffmpeg")" && pwd -P)/$(basename "$ffmpeg")"
java "-Dmusictoastenhanced.ffmpeg=$ffmpeg" -cp "$tmp" CodecSmokeTest
