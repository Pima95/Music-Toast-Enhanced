// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import io.github.pima95.musictoastenhanced.audio.MusicPauseChannel;
import io.github.pima95.musictoastenhanced.audio.OggVorbisDuration;
import io.github.pima95.musictoastenhanced.mixin.MusicManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.resources.sounds.SoundInstance;
import io.github.pima95.musictoastenhanced.gui.SeekMath;
import net.minecraft.resources.ResourceLocation;

/** GUI-owned tracker. Metadata I/O runs off the render thread; AL reads run on the audio executor. */
public final class MusicProgressTracker {
    public record Progress(double elapsed, double duration, SoundInstance instance, ChannelAccess.ChannelHandle handle) {
        public boolean canSeek() {
            return instance != null && handle != null && Double.isFinite(elapsed) && Double.isFinite(duration) && duration > 0;
        }
        public boolean sameTrack(Progress other) {
            return other != null && instance == other.instance && handle == other.handle;
        }
    }

    public static void seek(Minecraft client, Progress expected, double fraction) {
        if (expected == null || !expected.canSeek()) return;
        MusicSeek.request(client, expected.instance(), expected.handle(), SeekMath.target(fraction, expected.duration()));
    }
    private record Position(ChannelAccess.ChannelHandle handle, double seconds) {}
    private static final AtomicLong RESOURCE_EPOCH = new AtomicLong();
    private final LinkedHashMap<ResourceLocation, CompletableFuture<Double>> durations = new LinkedHashMap<>();
    private long epoch = -1;
    private long lastProbe;
    private ChannelAccess.ChannelHandle lastHandle;
    private volatile Position position;

    public static void invalidateResources() { RESOURCE_EPOCH.incrementAndGet(); }

    public Progress sample(Minecraft client) {
        long currentEpoch = RESOURCE_EPOCH.get();
        if (epoch != currentEpoch) {
            durations.clear();
            epoch = currentEpoch;
            lastHandle = null;
            position = null;
        }
        var instance = ((MusicManagerAccessor) client.getMusicManager()).musictoastenhanced$getCurrentMusic();
        var handle = MusicChannelController.liveHandle(client, instance);
        if (handle == null || instance.getSound() == null) {
            lastHandle = null;
            position = null;
            return new Progress(Double.NaN, Double.NaN, null, null);
        }
        ResourceLocation path = instance.getSound().getPath();
        var future = durations.get(path);
        if (future == null) {
            var local = LocalPlayback.track(path);
            var resource = local == null ? client.getResourceManager().getResource(path) : java.util.Optional.<net.minecraft.server.packs.resources.Resource>empty();
            future = local != null ? CompletableFuture.completedFuture(local.audio().duration()) : resource.map(r -> CompletableFuture.supplyAsync(() -> {
                try (var in = new BufferedInputStream(r.open())) {
                    return OggVorbisDuration.read(in);
                } catch (IOException | RuntimeException e) {
                    return Double.NaN;
                }
            })).orElseGet(() -> CompletableFuture.completedFuture(Double.NaN));
            durations.put(path, future);
            if (durations.size() > 16) durations.remove(durations.keySet().iterator().next());
        }
        long now = System.nanoTime();
        if (handle != lastHandle || now - lastProbe >= 100_000_000L) {
            if (handle != lastHandle) position = null;
            lastHandle = handle;
            lastProbe = now;
            handle.execute(channel -> {
                double seconds = ((MusicPauseChannel) channel).musictoastenhanced$positionSeconds();
                position = new Position(handle, seconds);
            });
        }
        Position p = position;
        double elapsed = p != null && p.handle() == handle ? p.seconds() : Double.NaN;
        double duration = future.getNow(Double.NaN);
        if (Double.isFinite(elapsed) && Double.isFinite(duration)) elapsed = Math.clamp(elapsed, 0, duration);
        return new Progress(elapsed, duration, instance, handle);
    }

    public static String format(double seconds) {
        if (!Double.isFinite(seconds) || seconds < 0) return "--:--";
        long s = (long)seconds;
        long remainder = s % 60;
        return (s / 60) + ":" + (remainder < 10 ? "0" : "") + remainder;
    }
}
