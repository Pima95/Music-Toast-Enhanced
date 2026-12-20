// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.MouseButtonEvent;
import io.github.pima95.musictoastenhanced.gui.InventoryToastOverlay;
import io.github.pima95.musictoastenhanced.gui.HudToastOverlay;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import io.github.pima95.musictoastenhanced.gui.MusicToastHost;
import io.github.pima95.musictoastenhanced.gui.MusicToastControls;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(MouseHandler.class)
public abstract class InventoryMouseMixin {
    @Unique private Screen musictoastenhanced$pausePress;
    @Unique private MusicToastControls musictoastenhanced$pauseCapture;

    @Unique private MusicToastControls musictoastenhanced$pauseControls(Screen screen) {
        var client = Minecraft.getInstance();
        if (client.gui.screen() != screen || !(screen instanceof PauseScreen pause)
                || !pause.showsPauseMenu() || !client.options.musicToast().get().renderInPauseScreen()
                || client.options.getFinalSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC) <= 0) return null;
        return ((MusicToastHost) screen).musictoastenhanced$controls();
    }

    @Unique private void musictoastenhanced$cancelPausePress() {
        if (musictoastenhanced$pauseCapture != null) musictoastenhanced$pauseCapture.cancelCapture();
        musictoastenhanced$pauseCapture = null;
        musictoastenhanced$pausePress = null;
    }

    @Unique private boolean musictoastenhanced$pauseClick(Screen screen, MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        musictoastenhanced$cancelPausePress();
        var controls = musictoastenhanced$pauseControls(screen);
        if (controls == null || !controls.clickPause((PauseScreen) screen, event, doubleClick)) return false;
        musictoastenhanced$pausePress = screen;
        musictoastenhanced$pauseCapture = controls;
        return true;
    }
    @Redirect(method = "onButton", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"))
    private boolean musictoastenhanced$click(Screen screen, MouseButtonEvent event, boolean doubleClick) {
        return musictoastenhanced$pauseClick(screen, event, doubleClick) || HudToastOverlay.click(screen, event, doubleClick) || InventoryToastOverlay.click(screen, event, doubleClick) || screen.mouseClicked(event, doubleClick);
    }
    @Redirect(method = "onButton", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseReleased(Lnet/minecraft/client/input/MouseButtonEvent;)Z"))
    private boolean musictoastenhanced$release(Screen screen, MouseButtonEvent event) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && musictoastenhanced$pausePress != null) {
            boolean owned = musictoastenhanced$pausePress == screen;
            if (owned && musictoastenhanced$pauseControls(screen) == musictoastenhanced$pauseCapture)
                musictoastenhanced$pauseCapture.release(event);
            musictoastenhanced$cancelPausePress();
            if (owned) return true;
        }
        return HudToastOverlay.release(screen, event) || InventoryToastOverlay.release(screen, event) || screen.mouseReleased(event);
    }
    @Redirect(method = "handleAccumulatedMovement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseDragged(Lnet/minecraft/client/input/MouseButtonEvent;DD)Z"))
    private boolean musictoastenhanced$drag(Screen screen, MouseButtonEvent event, double dx, double dy) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && musictoastenhanced$pausePress == screen) {
            if (musictoastenhanced$pauseControls(screen) == musictoastenhanced$pauseCapture)
                musictoastenhanced$pauseCapture.drag(event, dx, dy);
            else musictoastenhanced$pauseCapture.cancelCapture();
            return true;
        }
        return HudToastOverlay.drag(screen, event, dx, dy) || InventoryToastOverlay.drag(screen, event, dx, dy) || screen.mouseDragged(event, dx, dy);
    }
}
