#!/usr/bin/env python3
"""Verify built release JAR metadata for the complete declared Minecraft support interval."""
import json
import sys
import zipfile
from pathlib import Path

directory, loader, label, fabric_range, minecraft_range, neoforge_range = sys.argv[1:]
jars = sorted(p for p in Path(directory).glob('*.jar') if not p.name.endswith('-sources.jar'))
expected_name = f'music-toast-enhanced-{loader}-{label}-1.0.0.jar'
if len(jars) != 1 or jars[0].name != expected_name:
    raise SystemExit(f'Expected a single {expected_name}, got {[p.name for p in jars]}')
with zipfile.ZipFile(jars[0]) as jar:
    if loader == 'fabric':
        data = json.loads(jar.read('fabric.mod.json'))
        actual = data['depends']['minecraft']
        if actual != fabric_range:
            raise SystemExit(f'Fabric metadata mismatch: {actual!r} != {fabric_range!r}')
    elif loader == 'neoforge':
        toml = jar.read('META-INF/neoforge.mods.toml').decode('utf-8')
        if f'versionRange="{minecraft_range}"' not in toml:
            raise SystemExit('NeoForge Minecraft version range missing from built metadata')
        if f'versionRange="{neoforge_range}"' not in toml:
            raise SystemExit('NeoForge dependency range missing from built metadata')
    else:
        raise SystemExit(f'Unexpected loader: {loader}')
print(f'Verified {jars[0].name} for {minecraft_range} / {fabric_range}')
