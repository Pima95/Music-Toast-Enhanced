// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.mixin;

import com.mojang.blaze3d.audio.Channel;
import io.github.pima95.bettermusictoast.BetterMusicToast;
import io.github.pima95.bettermusictoast.audio.MusicPauseChannel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Audio-thread-local pause flag, only set for the selected music channel. */
@Mixin(Channel.class)
public abstract class ChannelMixin implements MusicPauseChannel {
    @Shadow public abstract void pause();
    @Shadow public abstract void unpause();
    @Shadow public abstract boolean playing();
    @Unique private boolean bettermusictoast$manualPause;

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
