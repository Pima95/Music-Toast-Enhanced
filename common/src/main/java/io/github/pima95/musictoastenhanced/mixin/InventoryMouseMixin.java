// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import net.minecraft.client.input.MouseButtonEvent;
import io.github.pima95.musictoastenhanced.gui.InventoryToastOverlay;
import io.github.pima95.musictoastenhanced.gui.HudToastOverlay;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import io.github.pima95.musictoastenhanced.gui.MusicToastHost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(MouseHandler.class)
public abstract class InventoryMouseMixin {
    @Unique private Screen musictoastenhanced$foldPress;
    @Unique private boolean musictoastenhanced$pauseFold(Screen screen, double x, double y, int button) {
        var client = Minecraft.getInstance();
        if (button != 0 || client.gui.screen() != screen || !(screen instanceof PauseScreen pause)
                || !pause.showsPauseMenu() || !client.options.musicToast().get().renderInPauseScreen()
                || client.options.getFinalSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC) <= 0) return false;
        var controls = ((MusicToastHost) screen).musictoastenhanced$controls();
        if (controls == null || !controls.clickFold(x, y, button)) return false;
        musictoastenhanced$foldPress = screen;
        return true;
    }
    @Redirect(method = "onButton", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"))
    private boolean musictoastenhanced$click(Screen screen, MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) musictoastenhanced$foldPress = null;
        return musictoastenhanced$pauseFold(screen, event.x(), event.y(), event.button()) || HudToastOverlay.click(screen, event, doubleClick) || InventoryToastOverlay.click(screen, event, doubleClick) || screen.mouseClicked(event, doubleClick);
    }
    @Redirect(method = "onButton", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseReleased(Lnet/minecraft/client/input/MouseButtonEvent;)Z"))
    private boolean musictoastenhanced$release(Screen screen, MouseButtonEvent event) {
        if (event.button() == 0 && musictoastenhanced$foldPress != null) {
            boolean owned = musictoastenhanced$foldPress == screen;
            musictoastenhanced$foldPress = null;
            if (owned) return true;
        }
        return HudToastOverlay.release(screen, event) || InventoryToastOverlay.release(screen, event) || screen.mouseReleased(event);
    }
    @Redirect(method = "handleAccumulatedMovement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseDragged(Lnet/minecraft/client/input/MouseButtonEvent;DD)Z"))
    private boolean musictoastenhanced$drag(Screen screen, MouseButtonEvent event, double dx, double dy) {
        if (event.button() == 0 && musictoastenhanced$foldPress == screen) return true;
        return HudToastOverlay.drag(screen, event, dx, dy) || InventoryToastOverlay.drag(screen, event, dx, dy) || screen.mouseDragged(event, dx, dy);
    }
}
