// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.mixin;

import java.util.ArrayList;
import io.github.pima95.musictoastenhanced.gui.MusicToastOptionsScreen;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Replace only the vanilla toast option, in its existing row, with a submenu button. */
@Mixin(SoundOptionsScreen.class)
public abstract class SoundOptionsScreenMixin extends OptionsSubScreen {
    protected SoundOptionsScreenMixin(Screen parent, Options options, Component title) {
        super(parent, options, title);
    }

    @Redirect(method = "addOptions", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/OptionsList;addSmall([Lnet/minecraft/client/OptionInstance;)V"))
    private void musictoastenhanced$replaceToastOption(OptionsList target, OptionInstance<?>[] entries) {
        // Leave every unrelated vanilla option row untouched, including slider bookkeeping.
        boolean containsToast = false;
        for (OptionInstance<?> entry : entries) {
            if (entry == options.showNowPlayingToast()) containsToast = true;
        }
        if (!containsToast) {
            target.addSmall(entries);
            return;
        }

        // Minecraft 1.21.6 places the music frequency cycle button beside the toast toggle.
        // Preserve the row and its native frequency widget.
        var widgets = new ArrayList<AbstractWidget>(entries.length);
        for (OptionInstance<?> entry : entries) {
            if (entry == options.showNowPlayingToast()) {
                widgets.add(Button.builder(Component.translatable("options.musictoastenhanced.open"), button -> {
                    target.applyUnsavedChanges();
                    options.save();
                    if (minecraft != null) {
                        minecraft.setScreen(new MusicToastOptionsScreen(this, options));
                    }
                }).width(150).build());
            } else {
                widgets.add(entry.createButton(options));
            }
        }
        target.addSmall(widgets);
    }
}
