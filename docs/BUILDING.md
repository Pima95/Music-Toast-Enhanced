# Minecraft 26.4 and 26.4.1: building Music Toast Enhanced

Use JDK 25 and the repository Gradle Wrapper 9.8.1. The source branch `mc26.4` supports Minecraft `26.4.1` (default) and `26.4` for Fabric and NeoForge.

Windows:
```powershell
.\gradlew.bat clean build
.\gradlew.bat clean build -Pminecraft_version=26.4
```
Linux/macOS: use `./gradlew`. Each command produces version-specific JARs in `fabric/build/libs` and `neoforge/build/libs`. Do not rename a JAR to another game version. Use `./gradlew :fabric:runClient` or `./gradlew :neoforge:runClient` to test the relevant loader.

Audio: Java-only MP3, FLAC, WAV and AIFF; native OGG Vorbis. No FFmpeg runtime, bundled executable, or external installation. Codec regression tests and recursive executable scans run in CI. See `PORT_26.4.md`.
