# Custom music compatibility

The music controller observes the resolved SoundInstance owned by Minecraft's MusicManager, regardless of its namespace. Selection uses the current weighted sound event, and duration/seek open the resolved Ogg Vorbis path through the active ResourceManager, so standard resource-pack replacements, additions and mod-provided background music routed through MusicManager use the same path as vanilla. History stores the actual resource ID/path. Global audio reset invalidates duration caches and cancels pending seeks. Unsupported metadata leaves seek unavailable rather than guessing.

## Titles in the enhanced pause toast

1. Optional explicit translation `musictoastenhanced.track.<namespace>.<sound path with slashes replaced by dots>`.
2. Existing vanilla-style translation derived from the resolved sound ID.
3. Human-readable filename, with the namespace in parentheses for non-Minecraft tracks.

For example, for sound `example:music/forest/night_song`, a resource pack may supply in its language JSON:

```json
{
  "musictoastenhanced.track.example.music.forest.night_song": "Night in the Forest"
}
```

A pack replacing the bytes of a vanilla sound under the identical ID can provide the same override key for that ID, or override the existing vanilla translation. Without title metadata the actual identity of replacement audio cannot be inferred. No guessed composer name is added. Only the enhanced pause-menu title is changed; the transient vanilla notification remains vanilla.

## Limits

This is not a universal music player. Mods that bypass MusicManager, play unrelated MUSIC-category instances directly, use a custom decoder or their own audio engine, or inject a separate GUI need explicit integration. Do not commandeer all MUSIC-category channels: multiple independent tracks could be active, and stopping/restarting one may violate another mod's scheduling. Jukeboxes and ambient sound effects remain outside scope. A custom stream that does not match the ResourceManager Ogg bytes is not guaranteed to seek correctly.

## Pending integration test

- Install a small test resource pack with an added Ogg Vorbis track in an existing music event. Check Next/Previous, duration, pause and seek. Test the fallback and explicit translation above.
- Replace a vanilla track under its existing ID, with a different duration and an explicit title override. Verify duration and seek correspond to the replacement. Reload resources and confirm no stale duration.
- Test a mod or data-driven biome with a non-Minecraft music event managed by MusicManager.
- Verify missing or unsupported audio does not fabricate duration or throw. Test with both loaders.
- Independently managed music requires an identified mod and a dedicated adapter; not claimed as supported.

The prior maintainer test validates vanilla seeking, not these external integration cases.
