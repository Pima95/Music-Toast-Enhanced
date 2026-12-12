# Development setup

Install JDK 21. The included Gradle Wrapper pins Gradle 8.14.3. From the repository root:

```powershell
.\gradlew.bat clean build
.\gradlew.bat :fabric:runClient
.\gradlew.bat :neoforge:runClient
```

On Linux/macOS, substitute `./gradlew` for `.\gradlew.bat`.

The individual builds are `:fabric:build` and `:neoforge:build`; artifacts are in each module's `build/libs`. Import the root Gradle project in IntelliJ IDEA.

Versions are pinned in gradle.properties for Minecraft 1.21.6. The common directory is a shared source set, not a standalone JAR. Phase 1 registers a passive MusicManager mixin; playback controls are not yet wired. Full loader build and runtime verification of this phase are pending.

## Phase 1 smoke test

The regular build runs dependency-free controller regression checks for each loader. To run them directly:

```powershell
.\gradlew.bat :fabric:musicHistoryTest :neoforge:musicHistoryTest
```

Launch either client with the commands above. Keep music volume above zero, wait for a background track, and inspect the console or the respective module's `run/logs/latest.log` for `Music STARTED`, `Music CHANGED`, and `Music ENDED`. Repeat after joining a world, returning to the menu, and reloading resources. Entries report the event, selected sound identifier and actual resource path. Idle periods and repeated ticks should not spam logs. Observe normal vanilla music and notifications; this build adds no buttons or audio actions. A music engine active state does not guarantee audible playback.

The NeoForge 1.21.6 version is a beta. The project is licensed under Apache-2.0. Both loader metadata files use the shared mod_license property, and binary and source JARs include the root LICENSE.
