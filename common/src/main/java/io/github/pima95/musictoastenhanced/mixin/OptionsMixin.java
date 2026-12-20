// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import net.minecraft.client.Options;
import net.minecraft.client.MusicToastDisplayState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Change only the vanilla toast's initial default; Options.load still wins. */
@Mixin(Options.class)
public abstract class OptionsMixin {
    @Redirect(method = "<init>", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/MusicToastDisplayState;NEVER:Lnet/minecraft/client/MusicToastDisplayState;",
            opcode = org.objectweb.asm.Opcodes.GETSTATIC))
    private MusicToastDisplayState musictoastenhanced$enableToastDefault() {
        return MusicToastDisplayState.PAUSE_AND_TOAST;
    }
}
