# Building
Use JDK 21. Run `./gradlew clean build` (Windows: `gradlew.bat clean build`).
Fabric and NeoForge output their release JAR in their own build/libs directory.
The Java codec tests and music regression checks run during build. CI recursively inspects release JARs for native executables and scripts.
The standard game command is `./gradlew :fabric:runClient` or `./gradlew :neoforge:runClient`.
