// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import io.github.pima95.musictoastenhanced.gui.InventoryToastOverlay;
import io.github.pima95.musictoastenhanced.gui.HudToastOverlay;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(MouseHandler.class)
public abstract class InventoryMouseMixin {
    @Redirect(method = "onPress", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(DDI)Z"))
    private boolean musictoastenhanced$click(Screen screen, double x, double y, int button) {
        return HudToastOverlay.click(screen, x, y, button) || InventoryToastOverlay.click(screen, x, y, button) || screen.mouseClicked(x, y, button);
    }
    @Redirect(method = "onPress", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseReleased(DDI)Z"))
    private boolean musictoastenhanced$release(Screen screen, double x, double y, int button) {
        return HudToastOverlay.release(screen, x, y, button) || InventoryToastOverlay.release(screen, x, y, button) || screen.mouseReleased(x, y, button);
    }
    @Redirect(method = "handleAccumulatedMovement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseDragged(DDIDD)Z"))
    private boolean musictoastenhanced$drag(Screen screen, double x, double y, int button, double dx, double dy) {
        return HudToastOverlay.drag(screen, x, y, button, dx, dy) || InventoryToastOverlay.drag(screen, x, y, button, dx, dy) || screen.mouseDragged(x, y, button, dx, dy);
    }
}
