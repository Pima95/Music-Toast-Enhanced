# Development setup

Install JDK 21. The included Gradle Wrapper pins Gradle 8.14.3. From the repository root:

```powershell
.\gradlew.bat clean build
.\gradlew.bat :fabric:runClient
.\gradlew.bat :neoforge:runClient
```

On Linux/macOS, substitute `./gradlew` for `.\gradlew.bat`.

The individual builds are `:fabric:build` and `:neoforge:build`; artifacts are in each module's `build/libs`. Import the root Gradle project in IntelliJ IDEA.

Versions are pinned in gradle.properties for Minecraft 1.21.6. The common directory is a shared source set, not a standalone JAR. The initial mixin list is empty; playback controls are not yet wired. Build and runtime verification are pending.

The NeoForge 1.21.6 version is a beta. The project is licensed under Apache-2.0. Both loader metadata files use the shared mod_license property, and binary and source JARs include the root LICENSE.
