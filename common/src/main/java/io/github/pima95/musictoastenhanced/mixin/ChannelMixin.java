// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import com.mojang.blaze3d.audio.Channel;
import java.io.IOException;
import io.github.pima95.musictoastenhanced.audio.PreparedAudioStream;
import net.minecraft.client.sounds.AudioStream;
import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import io.github.pima95.musictoastenhanced.audio.MusicPauseChannel;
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
public abstract class ChannelMixin implements MusicPauseChannel, io.github.pima95.musictoastenhanced.audio.MusicDuckChannel {
    @Shadow public abstract void pause();
    @Shadow public abstract void play();
    @Shadow public abstract void attachBufferStream(AudioStream stream);
    @Shadow private AudioStream stream;
    @Shadow private int removeProcessedBuffers() { throw new AssertionError(); }
    @Shadow public abstract void unpause();
    @Shadow public abstract boolean playing();
    @Shadow @Final private int source;
    @Unique private boolean musictoastenhanced$manualPause;
    @Unique private double musictoastenhanced$removedSeconds;
    @Unique private float musictoastenhanced$baseGain = 1.0F;
    @Unique private float musictoastenhanced$duckGain = 1.0F;

    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "setVolume", at = @At("HEAD"), argsOnly = true)
    private float musictoastenhanced$applyDuck(float volume) {
        musictoastenhanced$baseGain = volume;
        return volume * musictoastenhanced$duckGain;
    }

    @Override public void musictoastenhanced$duck(float factor) {
        musictoastenhanced$duckGain = factor;
        AL10.alSourcef(source, AL10.AL_GAIN, musictoastenhanced$baseGain * factor);
    }

    @Inject(method = {"attachStaticBuffer", "attachBufferStream"}, at = @At("HEAD"))
    private void musictoastenhanced$resetPosition(CallbackInfo ci) {
        musictoastenhanced$removedSeconds = 0;
    }

    // OpenAL's second offset is relative to the remaining buffer queue.
    // Account for the exact PCM duration of buffers unqueued by vanilla before deletion.
    @Redirect(method = "removeProcessedBuffers", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/openal/AL10;alDeleteBuffers([I)V", remap = false))
    private void musictoastenhanced$rememberProcessedBuffers(int[] buffers) {
        for (int buffer : buffers) {
            int bytes = AL10.alGetBufferi(buffer, AL10.AL_SIZE);
            int channels = AL10.alGetBufferi(buffer, AL10.AL_CHANNELS);
            int bits = AL10.alGetBufferi(buffer, AL10.AL_BITS);
            int rate = AL10.alGetBufferi(buffer, AL10.AL_FREQUENCY);
            double bytesPerSecond = rate * (double)channels * bits / 8.0;
            if (bytesPerSecond > 0) musictoastenhanced$removedSeconds += bytes / bytesPerSecond;
        }
        AL10.alDeleteBuffers(buffers);
    }

    @Override public boolean musictoastenhanced$seekStatic(double seconds) {
        int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
        if (stream != null || (state != AL10.AL_PLAYING && state != AL10.AL_PAUSED)) return false;
        AL10.alSourcef(source, AL11.AL_SEC_OFFSET, (float)seconds);
        return AL10.alGetError() == AL10.AL_NO_ERROR;
    }

    /** Transfer ownership of the prepared decoder only if the channel is still live. */
    @Override public boolean musictoastenhanced$replaceStream(PreparedAudioStream replacement) {
        int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
        if (stream == null || (state != AL10.AL_PLAYING && state != AL10.AL_PAUSED)) return false;
        boolean wasPaused = state == AL10.AL_PAUSED || musictoastenhanced$manualPause;
        // Do not call Channel.stop(): that hook clears intentional pause state.
        AL10.alSourceStop(source);
        removeProcessedBuffers();
        if (AL10.alGetSourcei(source, AL10.AL_BUFFERS_QUEUED) != 0) {
            MusicToastEnhanced.LOGGER.warn("Music SEEK failed: old queue could not be emptied");
            return false;
        }
        try {
            stream.close();
        } catch (IOException e) {
            MusicToastEnhanced.LOGGER.warn("Music SEEK: old stream close failed", e);
        }
        stream = null;
        attachBufferStream(replacement);
        musictoastenhanced$removedSeconds = replacement.seconds();
        play();
        if (wasPaused) pause();
        return true;
    }

    @Override public double musictoastenhanced$positionSeconds() {
        int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
        if (state != AL10.AL_PLAYING && state != AL10.AL_PAUSED) return Double.NaN;
        float offset = AL10.alGetSourcef(source, AL11.AL_SEC_OFFSET);
        return Float.isFinite(offset) && offset >= 0 ? musictoastenhanced$removedSeconds + offset : Double.NaN;
    }

    @Override
    public boolean musictoastenhanced$isManuallyPaused() {
        return musictoastenhanced$manualPause;
    }

    @Override
    public void musictoastenhanced$togglePause() {
        if (musictoastenhanced$manualPause) {
            musictoastenhanced$manualPause = false;
            unpause();
            MusicToastEnhanced.LOGGER.info("Music RESUMED: existing audio channel");
        } else if (playing()) {
            pause();
            musictoastenhanced$manualPause = true;
            MusicToastEnhanced.LOGGER.info("Music PAUSED: existing audio channel");
        } else {
            MusicToastEnhanced.LOGGER.info("Music PAUSE ignored: channel is not playing");
        }
    }

    // Vanilla resumes all channels on closing the pause menu. Do not resume
    // the manually paused music until the player explicitly requests it.
    @Inject(method = "unpause", at = @At("HEAD"), cancellable = true)
    private void musictoastenhanced$keepManualPause(CallbackInfo ci) {
        if (musictoastenhanced$manualPause) ci.cancel();
    }

    @Inject(method = {"stop", "destroy"}, at = @At("HEAD"))
    private void musictoastenhanced$clearPause(CallbackInfo ci) {
        musictoastenhanced$manualPause = false;
        musictoastenhanced$duckGain = 1.0F;
    }
}
