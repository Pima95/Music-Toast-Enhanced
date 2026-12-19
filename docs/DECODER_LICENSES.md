# Portable multimedia decoder

Music Toast Enhanced source is Apache-2.0. The optional conversion component uses FFmpeg as a separate process, distributed inside development builds in unmodified platform archives from JavaCPP Presets for FFmpeg 8.1.2-1.5.14 (non-GPL classifiers). Original archive notices are retained. The explicit -Dmusictoastenhanced.ffmpeg=/absolute/path override permits replacing the executable.

- FFmpeg: https://ffmpeg.org/ — LGPL (the default preset build is LGPL v3; bundled libraries retain their own licenses).
- Source: https://ffmpeg.org/releases/ffmpeg-8.1.2.tar.xz
- Recipes and patches: https://github.com/bytedeco/javacpp-presets/tree/1.5.14/ffmpeg
- Preset notices: https://github.com/bytedeco/javacpp-presets/blob/1.5.14/ffmpeg/LICENSE.md
- Binary coordinates: https://repo.maven.apache.org/maven2/org/bytedeco/ffmpeg/8.1.2-1.5.14/
- Distribution requirements: https://ffmpeg.org/legal.html

**Public release gate:** verify exact archive licenses and build flags for each platform; make complete corresponding source including dependency sources, patches and build scripts available alongside actual binary distribution under applicable licenses. Review distribution platform and applicable patent requirements. These links document provenance; they do not certify complete redistribution compliance. No public release is authorized by this development change.

## Notice packaging and release evidence

The root [third-party register](../THIRD_PARTY_NOTICES.md) is packaged at `META-INF/THIRD_PARTY_NOTICES.md` in both loader builds. It is preliminary and does not replace original archive notices or complete license texts. Before publication, inspect both final JARs and all nested archives, reconcile the exact component inventory with corresponding source, preserve all required notices, and verify durable source access from each distribution channel. Record evidence per archive and release; keep the release gate open until verified. Review asset authorship and codec patent obligations separately.
