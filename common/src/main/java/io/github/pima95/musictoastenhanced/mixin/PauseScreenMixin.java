// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import io.github.pima95.musictoastenhanced.gui.MusicToastControls;
import io.github.pima95.musictoastenhanced.gui.MusicToastHost;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
    @Unique private boolean musictoastenhanced$renderedToast;

    protected PauseScreenMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("RETURN"))
    private void musictoastenhanced$initControls(CallbackInfo ci) {
        musictoastenhanced$controls = null;
        if (!io.github.pima95.musictoastenhanced.MusicToastEnhanced.DISABLE_CUSTOM_TOAST
                && !io.github.pima95.musictoastenhanced.MusicToastEnhanced.DISABLE_PAUSE_TOAST
                && ((PauseScreen)(Object)this).showsPauseMenu() && minecraft != null) {
            musictoastenhanced$controls = new MusicToastControls(minecraft, widget -> addWidget(widget));
        }
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void musictoastenhanced$beginFrame(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        musictoastenhanced$renderedToast = false;
        if (musictoastenhanced$controls != null) musictoastenhanced$controls.beginFrame(mouseX, mouseY, delta);
    }

    // Only the call from PauseScreen.render is allowed to use the extended renderer.
    // The gameplay notification also calls the static extractToast method.
    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/toasts/NowPlayingToast;extractToast(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;)V"))
    private void musictoastenhanced$renderPauseToast(GuiGraphicsExtractor graphics, Font font) {
        musictoastenhanced$renderedToast = true;
        var controls = musictoastenhanced$controls;
        if (minecraft != null && (!minecraft.options.musicToast().get().renderInPauseScreen()
                || minecraft.options.getFinalSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC) <= 0)) {
            if (controls != null) controls.suspendInventory();
            return;
        }
        if (controls == null) {
            NowPlayingToast.extractToast(graphics, font);
            return;
        }
        controls.setRenderingPauseToast(true);
        try {
            NowPlayingToast.extractToast(graphics, font);
        } finally {
            controls.setRenderingPauseToast(false);
        }
    }

    // Vanilla can omit the entire static toast call between songs. Render the
    // same scoped enhanced panel once, after native widgets, in that case.
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void musictoastenhanced$renderIdleToast(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (musictoastenhanced$renderedToast || musictoastenhanced$controls == null || minecraft == null
                || minecraft.player == null || !minecraft.options.musicToast().get().renderInPauseScreen()
                || minecraft.options.getFinalSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC) <= 0) return;
        // The shared fixed renderer already scopes its own identity matrix.
        musictoastenhanced$renderPauseToast(graphics, font);
    }

    @Override public MusicToastControls musictoastenhanced$controls() {
        return musictoastenhanced$controls;
    }
}
