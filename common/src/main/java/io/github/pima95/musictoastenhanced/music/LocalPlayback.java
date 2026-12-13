// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import io.github.pima95.musictoastenhanced.audio.LocalAudio;
import io.github.pima95.musictoastenhanced.gui.ToastPreferences;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicInfo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.Musics;
import net.minecraft.util.valueproviders.ConstantFloat;

/** Client-side catalog preparation and native sound identities. All selection is on the client thread. */
public final class LocalPlayback {
    public static final String HISTORY_EVENT = MusicToastEnhanced.MOD_ID + ":local";
    public record Track(String pack, Sound sound, String title, LocalAudio.Prepared audio) {}
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Music Toast local media"); t.setDaemon(true); return t;
    });
    private static final Map<ResourceLocation, Track> TRACKS = new ConcurrentHashMap<>();
    private static volatile List<Track> ready = List.of();
    private static List<String> order = List.of();
    private static volatile long generation;
    private static boolean initialized;
    private static ResourceLocation lastLocal;
    private static boolean lastWasLocal;
    private static MusicInfo pinnedInfo;
    private static SoundInstance pinnedInstance;
    private LocalPlayback() {}

    public static void ensure(Minecraft client) {
        var next = ToastPreferences.get(client.gameDirectory.toPath()).musicPackOrder();
        if (!initialized || !order.equals(next)) refresh(client);
    }

    public static void refresh(Minecraft client) {
        initialized = true;
        order = List.copyOf(ToastPreferences.get(client.gameDirectory.toPath()).musicPackOrder());
        var wanted = order;
        long ticket = ++generation;
        ready = ready.stream().filter(t -> wanted.contains(t.pack())).toList();
        if (wanted.stream().allMatch(LocalTrackLibrary.MINECRAFT::equals)) {
            ready = List.of();
            return;
        }
        var dir = client.gameDirectory.toPath();
        WORKER.execute(() -> {
            List<Track> next = new ArrayList<>();
            try {
                var packs = LocalTrackLibrary.scan(dir);
                for (String id : wanted) {
                    if (ticket != generation) return;
                    for (var pack : packs) {
                        if (!pack.id().equals(id)) continue;
                        Properties metadata;
                        try { metadata = TrackMetadata.read(pack); }
                        catch (IOException | IllegalArgumentException e) {
                            MusicToastEnhanced.LOGGER.warn("Invalid track metadata for {}", pack.title(), e);
                            metadata = new Properties();
                        }
                        for (var source : pack.tracks()) {
                            if (ticket != generation) return;
                            try {
                                var track = prepare(pack.id(), source, TrackMetadata.title(metadata, source));
                                next.add(track);
                                var snapshot = List.copyOf(next);
                                client.execute(() -> { if (ticket == generation) ready = snapshot; });
                            } catch (IOException | RuntimeException e) {
                                MusicToastEnhanced.LOGGER.warn("Local music skipped: {} ({})", source.name(), e.getMessage());
                            }
                        }
                    }
                }
            } catch (IOException | RuntimeException e) {
                MusicToastEnhanced.LOGGER.warn("Could not read local music library", e);
            }
            var snapshot = List.copyOf(next);
            client.execute(() -> {
                if (ticket == generation) {
                    ready = snapshot;
                    MusicToastEnhanced.LOGGER.info("Local music library ready: {} playable tracks", snapshot.size());
                }
            });
        });
    }

    private static Track prepare(String pack, LocalTrackLibrary.Source source, String title) throws IOException {
        String identity = source.path() + "|" + source.entry() + "|" + Files.size(source.path())
                + "|" + Files.getLastModifiedTime(source.path()).toMillis();
        String key = UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
        var id = ResourceLocation.fromNamespaceAndPath(MusicToastEnhanced.MOD_ID, "local/" + key);
        Sound sound = new Sound(id, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false, 16);
        Track previous = TRACKS.get(sound.getPath());
        if (previous != null && previous.pack().equals(pack)) {
            var updated = new Track(pack, previous.sound(), title, previous.audio());
            TRACKS.put(sound.getPath(), updated);
            return updated;
        }
        var audio = LocalAudio.prepare(source);
        var track = new Track(pack, sound, title, audio);
        TRACKS.put(sound.getPath(), track);
        MusicToastEnhanced.LOGGER.info("Local music prepared: {}", title);
        return track;
    }

    public static Track track(ResourceLocation path) { return TRACKS.get(path); }
    public static Track track(SoundInstance instance) {
        return instance == null || instance.getSound() == null ? null : track(instance.getSound().getPath());
    }
    public static boolean available() { return !ready.isEmpty(); }
    public static boolean selected(String path) {
        return ready.stream().anyMatch(t -> t.sound().getPath().toString().equals(path));
    }
    public static Sound historical(MusicTrack target) {
        return ready.stream().filter(t -> t.sound().getPath().toString().equals(target.resourcePath())
                && t.sound().getLocation().toString().equals(target.soundId())).map(Track::sound).findFirst().orElse(null);
    }

    /** Prefer a personal track first, alternate with native music if both are enabled. */
    public static Track choose(boolean vanillaEnabled) {
        var tracks = ready;
        if (tracks.isEmpty() || (vanillaEnabled && lastWasLocal)) return null;
        int previous = -1;
        for (int i = 0; i < tracks.size(); i++)
            if (tracks.get(i).sound().getPath().equals(lastLocal)) { previous = i; break; }
        return tracks.get((previous + 1) % tracks.size());
    }

    public static void started(SoundInstance instance, MusicInfo info) {
        var local = track(instance);
        lastWasLocal = local != null;
        if (local != null) {
            lastLocal = local.sound().getPath();
            pinnedInfo = info;
            pinnedInstance = instance;
        } else {
            pinnedInfo = null;
            pinnedInstance = null;
        }
    }

    /** Personal music uses a stable context while playing, including in otherwise silent biomes. */
    public static MusicInfo context(Minecraft client, MusicInfo vanilla, SoundInstance current) {
        if (current != null && current == pinnedInstance && pinnedInfo != null
                && client.getSoundManager().isActive(current)) return pinnedInfo;
        if (available() && (!MusicCommands.minecraftPackEnabled(client)
                || vanilla == null || vanilla.music() == null || vanilla.volume() <= 0))
            return new MusicInfo(Musics.GAME, 1.0F);
        return vanilla;
    }
}
