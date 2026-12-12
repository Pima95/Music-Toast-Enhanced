# Development setup

Install JDK 21. The included Gradle Wrapper pins Gradle 8.14.3. From the repository root:

```powershell
.\gradlew.bat clean build
.\gradlew.bat :fabric:runClient
.\gradlew.bat :neoforge:runClient
```

On Linux/macOS, substitute `./gradlew` for `.\gradlew.bat`.

The individual builds are `:fabric:build` and `:neoforge:build`; artifacts are in each module's `build/libs`. Import the root Gradle project in IntelliJ IDEA.

Versions are pinned in gradle.properties for Minecraft 1.21.6. The common directory is a shared source set, not a standalone JAR. Phase 1 registers a passive MusicManager mixin. Both loader CI builds passed and the maintainer reports successful initial gameplay testing. Phase 2 is in development; no finished UI is available.

## Phase 1 smoke test

The regular build runs dependency-free controller regression checks for each loader. To run them directly:

```powershell
.\gradlew.bat :fabric:musicHistoryTest :neoforge:musicHistoryTest
```

Launch either client with the commands above. Keep music volume above zero, wait for a background track, and inspect the console or the respective module's `run/logs/latest.log` for `Music STARTED`, `Music CHANGED`, and `Music ENDED`. Repeat after joining a world, returning to the menu, and reloading resources. Entries report the event, selected sound identifier and actual resource path. Idle periods and repeated ticks should not spam logs. Observe normal vanilla music and notifications; this build adds no buttons or audio actions. A music engine active state does not guarantee audible playback.

The NeoForge 1.21.6 version is a beta. The project is licensed under Apache-2.0. Both loader metadata files use the shared mod_license property, and binary and source JARs include the root LICENSE.

## Phase 2A smoke test — Next

1. Build and launch either client using Java 21.
2. Enter a world, enable music and wait until a track plays.
3. Open the pause menu and press **N** once (Ctrl+Alt+N is still accepted). The console should show `Music NEXT key detected`, `Music NEXT requested`, and `Music NEXT dispatched`, then an observed STARTED or CHANGED transition if a new sound becomes active. If the key log is absent, the input path has not fired. If dispatch is present but no new track becomes active, report the surrounding audio logs. A new `Music NEXT selected` line reports the actual event, final selection and original weighted draw. Manual Next prefers unseen or least recent sampled resources; a single-track pool or bounded sampling can still repeat.
4. Check that the ordinary interval is skipped, only background music is stopped, and other sounds (including jukebox records) are unaffected. Repeat during an idle music interval, after a world transition, and with music set to zero (respect vanilla settings).
5. Hold the shortcut briefly to verify no repeated skip requests, and check that it does not run outside PauseScreen.

This temporary shortcut will be replaced by native toast controls and configurable bindings. Previous, pause/resume, and the progress bar are not part of this increment. The original 0.3.0-dev build passed both loader CI jobs, but the maintainer reported that the shortcut did not skip. The maintainer confirms that the revised shortcut skips successfully, but reports three recurring songs. The repeat-reduction revision needs fresh compilation and runtime validation. Test repeated N presses in one biome and after changing biome, checking the event and sound fields. Natural transitions should remain vanilla.
