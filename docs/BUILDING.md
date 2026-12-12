# Development setup

Install JDK 21 and Gradle 8.14.3 (or use the Gradle wrapper once generated). From the repository root:

```powershell
gradle wrapper --gradle-version 8.14.3 --distribution-type bin
.\gradlew.bat clean build
.\gradlew.bat :fabric:runClient
.\gradlew.bat :neoforge:runClient
```

On Linux/macOS, substitute `./gradlew` for `.\gradlew.bat`.

The individual builds are `:fabric:build` and `:neoforge:build`; artifacts are in each module's `build/libs`. Import the root Gradle project in IntelliJ IDEA.

Versions are pinned in gradle.properties for Minecraft 1.21.6. The common directory is a shared source set, not a standalone JAR. The initial mixin list is empty; playback controls are not yet wired. Build and runtime verification are pending.

The NeoForge 1.21.6 version is a beta. License metadata is provisionally All Rights Reserved until the maintainer selects a license; no open-source license is granted by this scaffold.
