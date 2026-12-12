// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.mixin;

import io.github.pima95.bettermusictoast.gui.MusicToastControls;
import io.github.pima95.bettermusictoast.gui.MusicToastHost;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.toasts.NowPlayingToast;
import org.spongepowered.asm.mixin.injection.Redirect;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen implements MusicToastHost {
    @Unique private MusicToastControls bettermusictoast$controls;

    protected PauseScreenMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("RETURN"))
    private void bettermusictoast$initControls(CallbackInfo ci) {
        bettermusictoast$controls = null;
        if (((PauseScreen)(Object)this).showsPauseMenu() && minecraft != null) {
            bettermusictoast$controls = new MusicToastControls(minecraft, widget -> addWidget(widget));
        }
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void bettermusictoast$beginFrame(GuiGraphics g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (bettermusictoast$controls != null) bettermusictoast$controls.beginFrame(mouseX, mouseY, delta);
    }

    // Only the call from PauseScreen.render is allowed to use the extended renderer.
    // The gameplay notification also calls the static renderToast method.
    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/NowPlayingToast;renderToast(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;)V"))
    private void bettermusictoast$renderPauseToast(GuiGraphics graphics, Font font) {
        var controls = bettermusictoast$controls;
        if (controls == null) {
            NowPlayingToast.renderToast(graphics, font);
            return;
        }
        controls.setRenderingPauseToast(true);
        try {
            NowPlayingToast.renderToast(graphics, font);
        } finally {
            controls.setRenderingPauseToast(false);
        }
    }

    @Override public MusicToastControls bettermusictoast$controls() {
        return bettermusictoast$controls;
    }
}
