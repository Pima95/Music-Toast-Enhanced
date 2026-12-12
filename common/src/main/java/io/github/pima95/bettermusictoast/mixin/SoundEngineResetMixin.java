// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.mixin;

import io.github.pima95.bettermusictoast.music.MusicController;
import io.github.pima95.bettermusictoast.music.MusicProgressTracker;
import io.github.pima95.bettermusictoast.music.MusicSeek;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Global stop/reload is not a natural completion of a historical track. */
@Mixin(SoundEngine.class)
public abstract class SoundEngineResetMixin {
    @Inject(method = "stopAll", at = @At("HEAD"))
    private void bettermusictoast$resetObservation(CallbackInfo ci) {
        MusicSeek.cancel();
        MusicController.getInstance().audioReset();
        MusicProgressTracker.invalidateResources();
    }
}
