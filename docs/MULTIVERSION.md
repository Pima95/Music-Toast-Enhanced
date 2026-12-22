# Multi-version binary compatibility — 1.21.9-1.21.10
This branch deliberately produces **one JAR per loader for the entire Minecraft group** 1.21.9, 1.21.10.
The build selects an exact Minecraft version with `-Pminecraft_version=<version>` for dependency resolution and Java compilation, but the **packaged loader metadata declares the whole group**:
- Fabric Minecraft dependency: `>=1.21.9 <1.21.11`
- NeoForge Minecraft dependency: `[1.21.9,1.21.11)`
- NeoForge loader dependency: `[21.9.16-beta,21.11)`
- Stable archive base: `music-toast-enhanced-<loader>-1.21.9-1.21.10-1.0.0.jar`

CI builds each exact target and verifies version ranges in the produced JAR. **Range metadata alone does not establish cross-version bytecode compatibility**; a single selected binary per loader must also be launched and tested in **every** declared Minecraft version, and any runtime-only per-version compatibility patches must work on all of them. Do not represent a target-specific build as tested on all versions until game launches pass.

Windows with Java 21:
```powershell
git switch mc1.21.9-1.21.10
git pull
.\gradlew.bat --stop
.\gradlew.bat clean build
.\gradlew.bat clean build -Pminecraft_version=1.21.10
```
For a real compatibility test, build once (prefer the lowest supported version) and install **that exact same JAR** in each Minecraft version without rebuilding or renaming it. Use both Fabric and NeoForge; compare game logs, Mixin application, music controls, playlist import and UI.
