// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import io.github.pima95.musictoastenhanced.audio.MusicPauseChannel;
import io.github.pima95.musictoastenhanced.mixin.SoundManagerAccessor;
import io.github.pima95.musictoastenhanced.mixin.SoundEngineAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.sounds.SoundSource;

/** Never suspend the whole sound engine; dispatch only to the manager's music channel. */
final class MusicChannelController {
    private MusicChannelController() {}

    // Written on the audio executor, read on the client thread. Associate the result
    // with its exact channel so a new track never inherits an earlier pause icon.
    private record PauseSnapshot(ChannelAccess.ChannelHandle handle, boolean paused) {}
    private static volatile PauseSnapshot snapshot;

    static ChannelAccess.ChannelHandle liveHandle(Minecraft minecraft, SoundInstance instance) {
        if (instance == null || instance.getSource() != SoundSource.MUSIC
                || !minecraft.getSoundManager().isActive(instance)) return null;
        var engine = ((SoundManagerAccessor) minecraft.getSoundManager()).musictoastenhanced$getSoundEngine();
        var handle = ((SoundEngineAccessor) engine).musictoastenhanced$getChannels().get(instance);
        return handle == null || handle.isStopped() ? null : handle;
    }

    static boolean available(Minecraft minecraft, SoundInstance instance) {
        return liveHandle(minecraft, instance) != null;
    }

    static boolean paused(Minecraft minecraft, SoundInstance instance) {
        var handle = liveHandle(minecraft, instance);
        var state = snapshot;
        return handle != null && state != null && state.handle() == handle && state.paused();
    }

    static void toggle(Minecraft minecraft, SoundInstance instance) {
        var handle = liveHandle(minecraft, instance);
        if (handle == null) {
            MusicToastEnhanced.LOGGER.info("Music PAUSE ignored: no live channel");
            return;
        }
        handle.execute(channel -> {
            MusicPauseChannel pause = (MusicPauseChannel) channel;
            pause.musictoastenhanced$togglePause();
            snapshot = pause.musictoastenhanced$isManuallyPaused() ? new PauseSnapshot(handle, true) : null;
        });
    }
}
