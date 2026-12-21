# Minecraft 26.1 series: building Music Toast Enhanced

Use JDK 25 and the repository Gradle Wrapper 9.2.1. The source branch `mc26.1` supports Minecraft `26.1` (default), `26.1.1` and `26.1.2`, for both Fabric and NeoForge.

Windows:

```powershell
.\gradlew.bat clean build
.\gradlew.bat clean build -Pminecraft_version=26.1.1
.\gradlew.bat clean build -Pminecraft_version=26.1.2
```

Linux/macOS: use `./gradlew` instead. Each command produces version-specific files in `fabric/build/libs` and `neoforge/build/libs`; do not rename a JAR to another game version. `./gradlew :fabric:runClient` or `./gradlew :neoforge:runClient` starts the chosen loader.

The Java decoder supports OGG/Vorbis, WAV/PCM, MP3, FLAC and AIFF; no standalone FFmpeg, native archive or executable setup. Tests include shared music history, Java codec fixtures and recursive review of packaged release archives. See `PORT_26.1.md`.
