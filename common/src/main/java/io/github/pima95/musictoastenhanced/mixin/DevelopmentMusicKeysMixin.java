// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import net.minecraft.client.input.KeyEvent;
import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import io.github.pima95.musictoastenhanced.music.MusicCommands;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Temporary 0.3.0-dev smoke-test input. Restricted to PauseScreen.
 * Remove when the native controls and configurable bindings are implemented.
 */
@Mixin(KeyboardHandler.class)
public abstract class DevelopmentMusicKeysMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void musictoastenhanced$testControls(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (!(minecraft.gui.screen() instanceof PauseScreen)) return;
        int key = event.key(), modifiers = event.modifiers();
        if (window != minecraft.getWindow().handle() || (key != GLFW.GLFW_KEY_N && key != GLFW.GLFW_KEY_P && key != GLFW.GLFW_KEY_O)) return;
        // Ignore lock-key flags; accept plain N or the original Ctrl+Alt+N chord.
        int chord = modifiers & (GLFW.GLFW_MOD_SHIFT | GLFW.GLFW_MOD_CONTROL
                | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER);
        if (chord != 0 && chord != (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT)) return;
        if (action == GLFW.GLFW_PRESS) {
            if (key == GLFW.GLFW_KEY_N) {
                MusicToastEnhanced.LOGGER.info("Music NEXT key detected: modifiers={}", modifiers);
                MusicCommands.next(minecraft);
            } else if (key == GLFW.GLFW_KEY_P) {
                MusicToastEnhanced.LOGGER.info("Music PREVIOUS key detected: modifiers={}", modifiers);
                MusicCommands.previous(minecraft);
            } else {
                MusicCommands.togglePause(minecraft);
            }
        }
        // Consume this development chord, including repeats, only on the pause screen.
        ci.cancel();
    }
}
