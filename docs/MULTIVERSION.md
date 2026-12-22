# Multi-version binary compatibility — 26.1.x
This branch deliberately produces **one JAR per loader for the entire Minecraft group** 26.1, 26.1.1, 26.1.2.
The build selects an exact Minecraft version with `-Pminecraft_version=<version>` for dependency resolution and Java compilation, but the **packaged loader metadata declares the whole group**:
- Fabric Minecraft dependency: `>=26.1 <26.1.3`
- NeoForge Minecraft dependency: `[26.1,26.1.3)`
- NeoForge loader dependency: `[26.1.0.19-beta,26.1.3)`
- Stable archive base: `music-toast-enhanced-<loader>-26.1.x-1.0.0.jar`

CI builds each exact target and verifies version ranges in the produced JAR. **Range metadata alone does not establish cross-version bytecode compatibility**; a single selected binary per loader must also be launched and tested in **every** declared Minecraft version, and any runtime-only per-version compatibility patches must work on all of them. Do not represent a target-specific build as tested on all versions until game launches pass.

Windows with Java 25:
```powershell
git switch mc26.1
git pull
.\gradlew.bat --stop
.\gradlew.bat clean build
.\gradlew.bat clean build -Pminecraft_version=26.1.1
.\gradlew.bat clean build -Pminecraft_version=26.1.2
```
For a real compatibility test, build once (prefer the lowest supported version) and install **that exact same JAR** in each Minecraft version without rebuilding or renaming it. Use both Fabric and NeoForge; compare game logs, Mixin application, music controls, playlist import and UI.
