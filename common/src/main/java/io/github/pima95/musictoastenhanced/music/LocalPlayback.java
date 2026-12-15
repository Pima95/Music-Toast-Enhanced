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
    // At most one running preparation and one pending refresh. New selections
    // replace obsolete queued work; generation still guards every publication.
    private static final ThreadPoolExecutor WORKER = new ThreadPoolExecutor(1, 1, 0L,
            TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(1), r -> {
        Thread t = new Thread(r, "Music Toast local media"); t.setDaemon(true); return t;
    }, new ThreadPoolExecutor.DiscardOldestPolicy());
    private static final Map<ResourceLocation, Track> TRACKS = new ConcurrentHashMap<>();
    /** Publish the playlist and its lookup indexes together, only when its contents/order change. */
    private record Catalog(List<Track> tracks, List<ResourceLocation> paths, Map<String, Track> byPath,
                           List<String> withNative, List<String> withoutNative) {
        static Catalog build(List<Track> tracks, List<String> order) {
            var snapshot = List.copyOf(tracks);
            var paths = new ArrayList<ResourceLocation>(snapshot.size());
            var byPath = new HashMap<String, Track>();
            Map<String, List<String>> byPack = new LinkedHashMap<>();
            for (Track track : snapshot) {
                ResourceLocation path = track.sound().getPath();
                String key = path.toString();
                paths.add(path);
                byPath.putIfAbsent(key, track);
                byPack.computeIfAbsent(track.pack(), ignored -> new ArrayList<>()).add(key);
            }
            String nativeSlot = LocalTrackLibrary.MINECRAFT;
            return new Catalog(snapshot, List.copyOf(paths), Map.copyOf(byPath),
                    PlaybackSequence.ordered(order, byPack, nativeSlot, nativeSlot, true),
                    PlaybackSequence.ordered(order, byPack, nativeSlot, nativeSlot, false));
        }

        Track find(String path) { return path == null ? null : byPath.get(path); }
    }

    private static volatile Catalog ready = Catalog.build(List.of(), List.of());
    // Bound lifetime cache; do not remove files which may still be playing.
    private static long cachedBytes;
    private static final long MAX_CACHE_BYTES = 1024L * 1024 * 1024;
    public record PackStatus(int total, int playable, int failed, boolean preparing, String error) {
        public PackStatus(int total, int playable, int failed, boolean preparing) {
            this(total, playable, failed, preparing, "");
        }
    }
    private static volatile Map<String, PackStatus> statuses = Map.of();
    private static boolean preparing;
    private static boolean provisional;
    private static boolean provisionalPlayed;
    public static PackStatus status(String id) { return statuses.get(id); }
    public static boolean preparing() { return preparing; }
    private static List<String> order = List.of();
    private static volatile long generation;
    private static boolean initialized;
    private static final ShuffleCycle<ResourceLocation> SHUFFLE = new ShuffleCycle<>(new Random());
    private static boolean lastWasLocal;
    private static String lastSequential;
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
        WORKER.getQueue().clear();
        var wantedSet = Set.copyOf(wanted);
        ready = Catalog.build(ready.tracks().stream().filter(t -> wantedSet.contains(t.pack())).toList(), wanted);
        statuses = Map.of();
        provisional = false;
        provisionalPlayed = false;
        preparing = !Boolean.getBoolean("musictoastenhanced.disableLocalAudio")
                && wanted.stream().anyMatch(id -> !LocalTrackLibrary.MINECRAFT.equals(id));
        if (!preparing) {
            ready = Catalog.build(List.of(), wanted);
            SHUFFLE.retain(List.of());
            return;
        }
        var dir = client.gameDirectory.toPath();
        WORKER.execute(() -> {
            if (ticket != generation) return;
            List<Track> next = new ArrayList<>();
            Map<String, PackStatus> report = new LinkedHashMap<>();
            try {
                var packs = LocalTrackLibrary.selectedPacks(LocalTrackLibrary.scan(dir), wanted);
                for (var pack : packs) report.put(pack.id(), new PackStatus(pack.tracks().size(), 0, 0, true));
                publishStatus(client, ticket, report);
                for (var pack : packs) {
                    if (ticket != generation) return;
                    Properties metadata;
                    try { metadata = TrackMetadata.read(pack); }
                    catch (IOException | IllegalArgumentException e) {
                        MusicToastEnhanced.LOGGER.warn("Invalid track metadata for {}", pack.title(), e);
                        metadata = new Properties();
                    }
                    int playable = 0, failed = 0;
                    String firstError = "";
                    long lastUpdate = 0;
                    for (var source : pack.tracks()) {
                        if (ticket != generation) return;
                        try {
                            if (next.size() >= 512) throw new IOException("Selected track limit reached");
                            var track = prepare(pack.id(), source, TrackMetadata.title(metadata, source), dir, ticket);
                            if (ticket != generation) return;
                            next.add(track);
                            playable++;
                            if (next.size() == 1) {
                                var first = Catalog.build(List.of(track), wanted);
                                client.execute(() -> {
                                    if (ticket == generation && preparing && ready.tracks().isEmpty()) {
                                        ready = first;
                                        provisional = true;
                                        SHUFFLE.retain(first.paths());
                                    }
                                });
                            }
                        } catch (IOException | RuntimeException e) {
                            if (ticket != generation) return;
                            failed++;
                            if (firstError.isEmpty()) {
                                String message = source.name() + ": " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                                firstError = message.length() > 900 ? message.substring(0, 900) + "..." : message;
                            }
                            MusicToastEnhanced.LOGGER.warn("Local music skipped: pack={}, file={} ({})",
                                    pack.id(), source.name(), e.getMessage());
                            MusicToastEnhanced.LOGGER.debug("Local music decode failure", e);
                        }
                        report.put(pack.id(), new PackStatus(pack.tracks().size(), playable, failed, true, firstError));
                        long now = System.nanoTime();
                        if (lastUpdate == 0 || now - lastUpdate >= TimeUnit.MILLISECONDS.toNanos(100)) {
                            publishStatus(client, ticket, report);
                            lastUpdate = now;
                        }
                    }
                    report.put(pack.id(), new PackStatus(pack.tracks().size(), playable, failed, false, firstError));
                    publishStatus(client, ticket, report);
                }
            } catch (IOException | RuntimeException e) {
                MusicToastEnhanced.LOGGER.warn("Could not read local music library", e);
            }
            var snapshot = Catalog.build(next, wanted);
            var finalReport = Map.copyOf(report);
            client.execute(() -> {
                if (ticket == generation) {
                    // Complete the catalog atomically. The one provisional start cannot loop.
                    ready = snapshot;
                    provisional = false;
                    provisionalPlayed = false;
                    SHUFFLE.retain(snapshot.paths());
                    statuses = finalReport;
                    preparing = false;
                    MusicToastEnhanced.LOGGER.info("Local music library ready: {} playable tracks, selected={}",
                            snapshot.tracks().size(), wanted);
                }
            });
        });
    }

    private static void publishStatus(Minecraft client, long ticket, Map<String, PackStatus> report) {
        if (ticket != generation) return;
        var snapshot = Map.copyOf(report);
        client.execute(() -> { if (ticket == generation) statuses = snapshot; });
    }

    private static Track prepare(String pack, LocalTrackLibrary.Source source, String title,
                                 java.nio.file.Path gameDirectory, long ticket) throws IOException {
        LocalTrackLibrary.verifyFile(source.path());
        String identity = pack + "|" + source.path() + "|" + source.entry() + "|" + Files.size(source.path())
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
        if (TRACKS.size() >= 512 || cachedBytes >= MAX_CACHE_BYTES)
            throw new IOException("Session audio cache limit reached; restart to clear");
        var audio = LocalAudio.prepare(source, gameDirectory, () -> ticket != generation);
        long bytes;
        try {
            if (ticket != generation) throw new java.io.InterruptedIOException("Obsolete local preparation");
            bytes = Files.size(audio.converted());
            if (bytes > MAX_CACHE_BYTES - cachedBytes)
                throw new IOException("Session audio cache limit reached; restart to clear");
        } catch (IOException | RuntimeException e) {
            audio.discard();
            throw e;
        }
        cachedBytes += bytes;
        var track = new Track(pack, sound, title, audio);
        TRACKS.put(sound.getPath(), track);
        MusicToastEnhanced.LOGGER.info("Local music prepared: pack={}, file={}, title={}, method={}",
                pack, source.name(), title, audio.converted().getFileName().toString().startsWith("mte-native-")
                        ? (audio.vorbis() ? "native Vorbis" : "native PCM")
                        : switch (System.getProperty("musictoastenhanced.decoderIsolation", "compatibility")) {
                            case "windows-appcontainer" -> "FFmpeg (Windows AppContainer requested)";
                            case "linux-bwrap" -> "FFmpeg (Linux Bubblewrap requested)";
                            default -> "FFmpeg";
                        });
        return track;
    }

    public static Track track(ResourceLocation path) { return TRACKS.get(path); }
    public static Track track(SoundInstance instance) {
        return instance == null || instance.getSound() == null ? null : track(instance.getSound().getPath());
    }
    public static boolean available() { return !ready.tracks().isEmpty(); }
    public static boolean canStart() { return available() && (!provisional || !provisionalPlayed); }
    public static boolean selected(String path) { return ready.find(path) != null; }
    public static Sound historical(MusicTrack target) {
        Track track = ready.find(target.resourcePath());
        return track != null && track.sound().getLocation().toString().equals(target.soundId()) ? track.sound() : null;
    }

    /** Shuffle preserves native/local alternation. Ordered mode follows the selected list. */
    public static Track choose(boolean vanillaEnabled, boolean shuffle) {
        var catalog = ready;
        if (!canStart()) return null;
        if (shuffle) {
            if (vanillaEnabled && lastWasLocal) return null;
            var selected = SHUFFLE.choose(catalog.paths());
            return selected == null ? null : catalog.find(selected.toString());
        }
        var sequence = vanillaEnabled ? catalog.withNative() : catalog.withoutNative();
        return catalog.find(PlaybackSequence.next(sequence, lastSequential));
    }

    public static void started(SoundInstance instance, MusicInfo info) {
        var local = track(instance);
        lastWasLocal = local != null;
        lastSequential = local == null ? LocalTrackLibrary.MINECRAFT : local.sound().getPath().toString();
        if (local != null) {
            if (provisional) provisionalPlayed = true;
            SHUFFLE.started(local.sound().getPath());
            pinnedInfo = info;
            pinnedInstance = instance;
        } else {
            pinnedInfo = null;
            pinnedInstance = null;
        }
    }

    /** Check the unmodified situational music, not the synthetic local fallback. */
    public static boolean nativeEligible(Minecraft client, MusicInfo vanilla) {
        boolean hasMusic = vanilla != null && vanilla.music() != null;
        var event = hasMusic ? client.getSoundManager().getSoundEvent(vanilla.music().event().value().location()) : null;
        return LocalStartPolicy.nativeEligible(MusicCommands.minecraftPackEnabled(client),
                hasMusic, hasMusic && vanilla.volume() > 0, event != null && event.getWeight() > 0);
    }

    /** Personal music uses a stable context while playing, including in otherwise silent biomes. */
    public static MusicInfo context(Minecraft client, MusicInfo vanilla, SoundInstance current) {
        if (current != null && current == pinnedInstance && pinnedInfo != null
                && client.getSoundManager().isActive(current)) return pinnedInfo;
        if (available() && !nativeEligible(client, vanilla))
            return new MusicInfo(Musics.GAME, 1.0F);
        return vanilla;
    }
}
