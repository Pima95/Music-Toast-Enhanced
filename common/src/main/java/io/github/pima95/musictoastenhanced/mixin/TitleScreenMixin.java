// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;
import io.github.pima95.musictoastenhanced.gui.HudToastOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void musictoastenhanced$titleToast(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        HudToastOverlay.render(Minecraft.getInstance(), graphics, graphics.mouseX(), graphics.mouseY());
    }
}
