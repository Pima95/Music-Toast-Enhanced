# Third-party notices

Music Toast Enhanced is Apache-2.0; this does not relicense third-party software. FFmpeg is distributed as a separate executable in original JavaCPP Presets platform archives, version 8.1.2-1.5.14, non-GPL classifiers. Copyright belongs to the FFmpeg contributors and respective upstream authors. The preset identifies its standard build as LGPL v3. Original archive notices are retained.

Upstream notices: https://github.com/bytedeco/javacpp-presets/blob/1.5.14/ffmpeg/LICENSE.md
FFmpeg source: https://ffmpeg.org/releases/ffmpeg-8.1.2.tar.xz
Build recipes and patches: https://github.com/bytedeco/javacpp-presets/tree/1.5.14/ffmpeg
License guidance: https://ffmpeg.org/legal.html
Replacement executable: -Dmusictoastenhanced.ffmpeg=/absolute/path

## Preliminary native dependency register

The following entries describe upstream recipe components, not a verified binary SBOM. License identifiers are indicative; exact version-specific notices, alternative terms and patent grants must be checked against corresponding source before release.

| Component | Recipe version | Upstream license family |
|---|---|---|
| LAME | 3.100 | LGPL |
| Speex | 1.2.1 | BSD |
| Opus | 1.3.1 | BSD |
| OpenCORE AMR | 0.1.6 | Apache-2.0 |
| VisualOn AMR-WB encoder | 0.1.3 | Apache-2.0 |
| zlib | 1.3.2 | zlib |
| OpenSSL | 3.5.7 | Apache-2.0 |
| libxml2 | 2.9.12 | MIT |
| SRT | 1.5.6 | MPL-2.0 |
| FreeType | 2.14.3 | FTL or GPL |
| HarfBuzz | 14.3.0 | MIT-style |
| WebP | 1.6.0 | BSD |
| zimg | 3.0.6 | WTFPL |
| OpenH264 | 2.6.0 | BSD |
| libvpx | 1.16.0 | BSD |
| AOM | 3.14.1 | BSD |
| SVT-AV1 | 4.2.0 | BSD |
| Media SDK dispatcher | 1.35.1 | verify exact terms |

Fabric Loader, Fabric API and NeoForge are separately supplied loader dependencies; verify any actual embedded dependencies independently. Minecraft assets and user-imported media are not relicensed by this notice.

## Release requirements (open)

For each of the five pinned archives, record SHA-256, exact build configuration, source revision, linked components, complete applicable license texts and copyright notices. Preserve original notices. Provide complete corresponding source, including applicable dependency source, patches and build/install scripts, through a durable distribution channel meeting the applicable license terms. Verify access from the binary distribution page and retain evidence for each released version. Upstream links alone are not proof of corresponding-source availability. Review replacement/relinking rights and avoid restrictions on permitted reverse engineering. Review codec patent obligations and asset provenance separately.

This register is not a legal certification or authorization to publish. See docs/DECODER_LICENSES.md and docs/RELEASE_GATES.md in the repository.
