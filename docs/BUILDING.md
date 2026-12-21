# Minecraft 26.2: building Music Toast Enhanced

Use JDK 25 and the repository Gradle Wrapper 9.5.1. The source branch `mc26.2` supports Minecraft `26.2` for Fabric and NeoForge.

Windows: `.\\gradlew.bat clean build`; Linux/macOS: `./gradlew clean build`. Release JARs are written to `fabric/build/libs` and `neoforge/build/libs`. `./gradlew :fabric:runClient` or `./gradlew :neoforge:runClient` starts the corresponding loader.

Audio: Java-only MP3, FLAC, WAV and AIFF; native OGG Vorbis. No FFmpeg runtime, bundled executable, or external installation. Codec regression tests and recursive executable scans run in CI. See `PORT_26.2.md`.
