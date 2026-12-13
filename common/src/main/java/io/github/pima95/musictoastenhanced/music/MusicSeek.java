// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import io.github.pima95.musictoastenhanced.audio.MusicPauseChannel;
import io.github.pima95.musictoastenhanced.audio.PreparedAudioStream;
import io.github.pima95.musictoastenhanced.mixin.ChannelHandleAccessor;
import io.github.pima95.musictoastenhanced.mixin.MusicManagerAccessor;
import io.github.pima95.musictoastenhanced.mixin.SoundManagerAccessor;
import io.github.pima95.musictoastenhanced.mixin.SoundEngineAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.server.packs.resources.Resource;

/** One latest seek request. Decoder preparation is off-thread; OpenAL stays on its executor. */
public final class MusicSeek {
    private static final AtomicReference<Request> CURRENT = new AtomicReference<>();
    private MusicSeek() {}

    private static final class Request {
        final SoundInstance instance;
        final ChannelAccess.ChannelHandle handle;
        final double seconds;
        final boolean streaming;
        private boolean cancelled;
        private PreparedAudioStream prepared;

        Request(SoundInstance instance, ChannelAccess.ChannelHandle handle, double seconds, boolean streaming) {
            this.instance = instance; this.handle = handle; this.seconds = seconds; this.streaming = streaming;
        }

        synchronized boolean cancelled() { return cancelled; }

        synchronized boolean publish(PreparedAudioStream stream) {
            if (cancelled) return false;
            prepared = stream;
            return true;
        }

        synchronized PreparedAudioStream take() {
            var stream = prepared;
            prepared = null;
            return stream;
        }

        synchronized void cancel() {
            cancelled = true;
            close(prepared);
            prepared = null;
        }
    }

    public static void cancel() {
        var r = CURRENT.getAndSet(null);
        if (r != null) r.cancel();
    }

    private static void close(PreparedAudioStream stream) {
        if (stream != null) try { stream.close(); } catch (IOException ignored) { }
    }

    private static boolean current(Minecraft client, Request r) {
        return CURRENT.get() == r && !r.cancelled()
                && ((MusicManagerAccessor) client.getMusicManager()).musictoastenhanced$getCurrentMusic() == r.instance
                && MusicChannelController.liveHandle(client, r.instance) == r.handle;
    }

    static void request(Minecraft client, SoundInstance instance, ChannelAccess.ChannelHandle handle, double seconds) {
        if (!Double.isFinite(seconds) || seconds < 0
                || ((MusicManagerAccessor) client.getMusicManager()).musictoastenhanced$getCurrentMusic() != instance
                || MusicChannelController.liveHandle(client, instance) != handle || instance.getSound() == null) return;
        boolean streaming = instance.getSound().shouldStream();
        var local = LocalPlayback.track(instance);
        var resource = local == null ? client.getResourceManager().getResource(instance.getSound().getPath()) : java.util.Optional.<Resource>empty();
        if (streaming && resource.isEmpty() && local == null) return;
        Request r = new Request(instance, handle, seconds, streaming);
        Request previous = CURRENT.getAndSet(r);
        if (previous != null) previous.cancel();
        if (!streaming) {
            dispatch(client, r);
        } else {
            // No decoding or file I/O on the render or audio thread.
            CompletableFuture.runAsync(() -> prepare(client, r, resource.orElse(null), local));
        }
    }

    private static void prepare(Minecraft client, Request r, Resource resource, LocalPlayback.Track local) {
        if (r.cancelled()) return;
        PreparedAudioStream prepared = null;
        try {
            AudioStream decoder;
            if (local != null) decoder = local.audio().open();
            else {
                var input = new BufferedInputStream(resource.open());
                try { decoder = new JOrbisAudioStream(input); }
                catch (IOException | RuntimeException e) { input.close(); throw e; }
            }
            try {
                prepared = PreparedAudioStream.prepare(decoder, r.seconds, r::cancelled);
            } catch (IOException | RuntimeException e) {
                decoder.close();
                throw e;
            }
            if (!r.publish(prepared)) {
                close(prepared);
                return;
            }
            client.execute(() -> dispatch(client, r));
        } catch (IOException | RuntimeException e) {
            if (!r.cancelled()) MusicToastEnhanced.LOGGER.warn("Music SEEK preparation failed", e);
            CURRENT.compareAndSet(r, null);
            r.cancel();
        }
    }

    private static void dispatch(Minecraft client, Request r) {
        if (!current(client, r)) {
            CURRENT.compareAndSet(r, null);
            r.cancel();
            return;
        }
        var engine = ((SoundManagerAccessor)client.getSoundManager()).musictoastenhanced$getSoundEngine();
        // Access the exact handle on the sound executor, including the null-channel case.
        // Unlike ChannelHandle.execute(), the cleanup code also runs if the handle was released.
        ((SoundEngineAccessor)engine).musictoastenhanced$getExecutor().execute(() -> {
            PreparedAudioStream prepared = r.take();
            boolean transferred = false;
            try {
                if (CURRENT.get() != r || r.cancelled()) return;
                var channel = ((ChannelHandleAccessor)r.handle).musictoastenhanced$getChannel();
                if (channel == null || channel.stopped()) return;
                var audio = (MusicPauseChannel)channel;
                boolean success;
                if (r.streaming) {
                    success = prepared != null && audio.musictoastenhanced$replaceStream(prepared);
                    transferred = success;
                } else {
                    success = audio.musictoastenhanced$seekStatic(r.seconds);
                }
                if (success) MusicToastEnhanced.LOGGER.info("Music SEEK applied: {}s", r.seconds);
                else MusicToastEnhanced.LOGGER.warn("Music SEEK could not be applied to the active channel");
            } finally {
                if (!transferred) close(prepared);
                CURRENT.compareAndSet(r, null);
                r.cancel();
            }
        });
    }
}
