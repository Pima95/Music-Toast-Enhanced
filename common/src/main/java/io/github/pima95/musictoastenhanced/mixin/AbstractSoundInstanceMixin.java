// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import io.github.pima95.musictoastenhanced.music.MusicSelection;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep the vanilla event and its weighted entries, changing only explicit music command selection. */
@Mixin(AbstractSoundInstance.class)
public abstract class AbstractSoundInstanceMixin {
    @Shadow protected Sound sound;

    @Inject(method = "resolveAndSelectSound", at = @At("RETURN"))
    private void musictoastenhanced$preferDifferentTrack(SoundManager manager,
            CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            SoundInstance instance = (SoundInstance) (Object) this;
            sound = MusicSelection.select(instance, instance.getSoundEvent(), sound);
        }
    }
}
