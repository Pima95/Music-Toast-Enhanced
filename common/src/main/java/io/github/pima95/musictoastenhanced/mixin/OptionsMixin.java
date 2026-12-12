// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Change only the vanilla toast's initial default; Options.load still wins. */
@Mixin(Options.class)
public abstract class OptionsMixin {
    @ModifyArgs(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/OptionInstance;createBoolean(Ljava/lang/String;Lnet/minecraft/client/OptionInstance$TooltipSupplier;ZLjava/util/function/Consumer;)Lnet/minecraft/client/OptionInstance;"))
    private void musictoastenhanced$enableToastDefault(Args args) {
        if ("options.showNowPlayingToast".equals(args.get(0))) args.set(2, true);
    }
}
