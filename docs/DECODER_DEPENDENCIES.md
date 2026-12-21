# Java audio
The native OGG Vorbis and compatible PCM paths do not change bytes. JLayer decodes MP3; jFLAC decodes 16/24-bit FLAC; Java Sound converts PCM WAV/AIFF. Only mono/stereo, bounded data and fixed sample rate are admitted. Unsupported formats are not listed or accepted by HTTPS import. No native decoder, shell or runtime dependency download is used. See THIRD_PARTY_NOTICES.md.
The decoder runs inside the JVM; cancellation is cooperative, not process isolation. Malformed input is rejected where detected, and in-game and security verification remain necessary before release.
