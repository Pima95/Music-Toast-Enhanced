// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.mixin;

import com.mojang.blaze3d.audio.Channel;
import java.io.IOException;
import io.github.pima95.bettermusictoast.audio.PreparedAudioStream;
import net.minecraft.client.sounds.AudioStream;
import io.github.pima95.bettermusictoast.BetterMusicToast;
import io.github.pima95.bettermusictoast.audio.MusicPauseChannel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Audio-thread-local pause flag, only set for the selected music channel. */
@Mixin(Channel.class)
public abstract class ChannelMixin implements MusicPauseChannel {
    @Shadow public abstract void pause();
    @Shadow public abstract void play();
    @Shadow public abstract void attachBufferStream(AudioStream stream);
    @Shadow private AudioStream stream;
    @Shadow private int removeProcessedBuffers() { throw new AssertionError(); }
    @Shadow public abstract void unpause();
    @Shadow public abstract boolean playing();
    @Shadow @Final private int source;
    @Unique private boolean bettermusictoast$manualPause;
    @Unique private double bettermusictoast$removedSeconds;

    @Inject(method = {"attachStaticBuffer", "attachBufferStream"}, at = @At("HEAD"))
    private void bettermusictoast$resetPosition(CallbackInfo ci) {
        bettermusictoast$removedSeconds = 0;
    }

    // OpenAL's second offset is relative to the remaining buffer queue.
    // Account for the exact PCM duration of buffers unqueued by vanilla before deletion.
    @Redirect(method = "removeProcessedBuffers", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/openal/AL10;alDeleteBuffers([I)V", remap = false))
    private void bettermusictoast$rememberProcessedBuffers(int[] buffers) {
        for (int buffer : buffers) {
            int bytes = AL10.alGetBufferi(buffer, AL10.AL_SIZE);
            int channels = AL10.alGetBufferi(buffer, AL10.AL_CHANNELS);
            int bits = AL10.alGetBufferi(buffer, AL10.AL_BITS);
            int rate = AL10.alGetBufferi(buffer, AL10.AL_FREQUENCY);
            double bytesPerSecond = rate * (double)channels * bits / 8.0;
            if (bytesPerSecond > 0) bettermusictoast$removedSeconds += bytes / bytesPerSecond;
        }
        AL10.alDeleteBuffers(buffers);
    }

    @Override public boolean bettermusictoast$seekStatic(double seconds) {
        int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
        if (stream != null || (state != AL10.AL_PLAYING && state != AL10.AL_PAUSED)) return false;
        AL10.alSourcef(source, AL11.AL_SEC_OFFSET, (float)seconds);
        return AL10.alGetError() == AL10.AL_NO_ERROR;
    }

    /** Transfer ownership of the prepared decoder only if the channel is still live. */
    @Override public boolean bettermusictoast$replaceStream(PreparedAudioStream replacement) {
        int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
        if (stream == null || (state != AL10.AL_PLAYING && state != AL10.AL_PAUSED)) return false;
        boolean wasPaused = state == AL10.AL_PAUSED || bettermusictoast$manualPause;
        // Do not call Channel.stop(): that hook clears intentional pause state.
        AL10.alSourceStop(source);
        removeProcessedBuffers();
        if (AL10.alGetSourcei(source, AL10.AL_BUFFERS_QUEUED) != 0) {
            BetterMusicToast.LOGGER.warn("Music SEEK failed: old queue could not be emptied");
            return false;
        }
        try {
            stream.close();
        } catch (IOException e) {
            BetterMusicToast.LOGGER.warn("Music SEEK: old stream close failed", e);
        }
        stream = null;
        attachBufferStream(replacement);
        bettermusictoast$removedSeconds = replacement.seconds();
        play();
        if (wasPaused) pause();
        return true;
    }

    @Override public double bettermusictoast$positionSeconds() {
        int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
        if (state != AL10.AL_PLAYING && state != AL10.AL_PAUSED) return Double.NaN;
        float offset = AL10.alGetSourcef(source, AL11.AL_SEC_OFFSET);
        return Float.isFinite(offset) && offset >= 0 ? bettermusictoast$removedSeconds + offset : Double.NaN;
    }

    @Override
    public boolean bettermusictoast$isManuallyPaused() {
        return bettermusictoast$manualPause;
    }

    @Override
    public void bettermusictoast$togglePause() {
        if (bettermusictoast$manualPause) {
            bettermusictoast$manualPause = false;
            unpause();
            BetterMusicToast.LOGGER.info("Music RESUMED: existing audio channel");
        } else if (playing()) {
            pause();
            bettermusictoast$manualPause = true;
            BetterMusicToast.LOGGER.info("Music PAUSED: existing audio channel");
        } else {
            BetterMusicToast.LOGGER.info("Music PAUSE ignored: channel is not playing");
        }
    }

    // Vanilla resumes all channels on closing the pause menu. Do not resume
    // the manually paused music until the player explicitly requests it.
    @Inject(method = "unpause", at = @At("HEAD"), cancellable = true)
    private void bettermusictoast$keepManualPause(CallbackInfo ci) {
        if (bettermusictoast$manualPause) ci.cancel();
    }

    @Inject(method = {"stop", "destroy"}, at = @At("HEAD"))
    private void bettermusictoast$clearPause(CallbackInfo ci) {
        bettermusictoast$manualPause = false;
    }
}
