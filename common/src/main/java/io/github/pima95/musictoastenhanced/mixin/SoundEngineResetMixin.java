// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import io.github.pima95.musictoastenhanced.music.MusicController;
import io.github.pima95.musictoastenhanced.music.MusicProgressTracker;
import io.github.pima95.musictoastenhanced.music.MusicSeek;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Global stop/reload is not a natural completion of a historical track. */
@Mixin(SoundEngine.class)
public abstract class SoundEngineResetMixin {
    @Inject(method = "stopAll", at = @At("HEAD"))
    private void musictoastenhanced$resetObservation(CallbackInfo ci) {
        MusicSeek.cancel();
        MusicController.getInstance().audioReset();
        MusicProgressTracker.invalidateResources();
    }
}
