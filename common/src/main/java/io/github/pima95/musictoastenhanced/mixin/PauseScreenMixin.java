// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import io.github.pima95.musictoastenhanced.gui.MusicToastControls;
import io.github.pima95.musictoastenhanced.gui.MusicToastHost;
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
    @Unique private MusicToastControls musictoastenhanced$controls;

    protected PauseScreenMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("RETURN"))
    private void musictoastenhanced$initControls(CallbackInfo ci) {
        musictoastenhanced$controls = null;
        if (((PauseScreen)(Object)this).showsPauseMenu() && minecraft != null) {
            musictoastenhanced$controls = new MusicToastControls(minecraft, widget -> addWidget(widget));
        }
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void musictoastenhanced$beginFrame(GuiGraphics g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (musictoastenhanced$controls != null) musictoastenhanced$controls.beginFrame(mouseX, mouseY, delta);
    }

    // Only the call from PauseScreen.render is allowed to use the extended renderer.
    // The gameplay notification also calls the static renderToast method.
    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/NowPlayingToast;renderToast(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;)V"))
    private void musictoastenhanced$renderPauseToast(GuiGraphics graphics, Font font) {
        var controls = musictoastenhanced$controls;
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

    @Override public MusicToastControls musictoastenhanced$controls() {
        return musictoastenhanced$controls;
    }
}
