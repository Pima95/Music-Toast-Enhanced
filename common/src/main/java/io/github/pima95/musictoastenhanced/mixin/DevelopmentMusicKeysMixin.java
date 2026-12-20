// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import net.minecraft.client.input.KeyEvent;
import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import io.github.pima95.musictoastenhanced.music.MusicCommands;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import com.mojang.blaze3d.platform.InputConstants;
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
        if (window != minecraft.getWindow().handle() || (key != InputConstants.KEY_N && key != InputConstants.KEY_P && key != InputConstants.KEY_O)) return;
        // Ignore lock-key flags; accept plain N or the original Ctrl+Alt+N chord.
        int chord = modifiers & (InputConstants.MOD_SHIFT | InputConstants.MOD_CONTROL
                | InputConstants.MOD_ALT | InputConstants.MOD_SUPER);
        // SDL represents left/right modifier keys with separate bits.
        if (chord != 0 && ((chord & (InputConstants.MOD_SHIFT | InputConstants.MOD_SUPER)) != 0
                || (chord & InputConstants.MOD_CONTROL) == 0
                || (chord & InputConstants.MOD_ALT) == 0)) return;
        if (action == InputConstants.PRESS) {
            if (key == InputConstants.KEY_N) {
                MusicToastEnhanced.LOGGER.info("Music NEXT key detected: modifiers={}", modifiers);
                MusicCommands.next(minecraft);
            } else if (key == InputConstants.KEY_P) {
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
