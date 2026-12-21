# Building
Use JDK 21. Run `./gradlew clean build` (Windows: `gradlew.bat clean build`).
Fabric and NeoForge output their release JAR in their own build/libs directory.
The Java codec tests and music regression checks run during build. CI recursively inspects release JARs for native executables and scripts.
The standard game command is `./gradlew :fabric:runClient` or `./gradlew :neoforge:runClient`.

Version-specific build commands:
- Minecraft 1.21.9 (default): `./gradlew clean build`
- Minecraft 1.21.10: `./gradlew clean build -Pminecraft_version=1.21.10`
Each build produces a JAR restricted to the selected Minecraft version; do not relabel 1.21.9 as 1.21.10.
