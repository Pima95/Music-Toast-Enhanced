// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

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
        if (button != 0 || client.screen != screen || !(screen instanceof PauseScreen pause)
                || !pause.showsPauseMenu() || !client.options.showNowPlayingToast().get()
                || client.options.getFinalSoundSourceVolume(net.minecraft.sounds.SoundSource.MUSIC) <= 0) return false;
        var controls = ((MusicToastHost) screen).musictoastenhanced$controls();
        if (controls == null || !controls.clickFold(x, y, button)) return false;
        musictoastenhanced$foldPress = screen;
        return true;
    }
    @Redirect(method = "onPress", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(DDI)Z"))
    private boolean musictoastenhanced$click(Screen screen, double x, double y, int button) {
        if (button == 0) musictoastenhanced$foldPress = null;
        return musictoastenhanced$pauseFold(screen, x, y, button) || HudToastOverlay.click(screen, x, y, button) || InventoryToastOverlay.click(screen, x, y, button) || screen.mouseClicked(x, y, button);
    }
    @Redirect(method = "onPress", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseReleased(DDI)Z"))
    private boolean musictoastenhanced$release(Screen screen, double x, double y, int button) {
        if (button == 0 && musictoastenhanced$foldPress != null) {
            boolean owned = musictoastenhanced$foldPress == screen;
            musictoastenhanced$foldPress = null;
            if (owned) return true;
        }
        return HudToastOverlay.release(screen, x, y, button) || InventoryToastOverlay.release(screen, x, y, button) || screen.mouseReleased(x, y, button);
    }
    @Redirect(method = "handleAccumulatedMovement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseDragged(DDIDD)Z"))
    private boolean musictoastenhanced$drag(Screen screen, double x, double y, int button, double dx, double dy) {
        if (button == 0 && musictoastenhanced$foldPress == screen) return true;
        return HudToastOverlay.drag(screen, x, y, button, dx, dy) || InventoryToastOverlay.drag(screen, x, y, button, dx, dy) || screen.mouseDragged(x, y, button, dx, dy);
    }
}
