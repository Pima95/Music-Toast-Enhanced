// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;

/** Native options list and footer; the existing vanilla option remains the source of truth. */
public final class MusicToastOptionsScreen extends OptionsSubScreen {
    public MusicToastOptionsScreen(Screen parent, Options options) {
        super(parent, options, Component.translatable("options.musictoastenhanced.title"));
    }

    @Override
    protected void addOptions() {
        list.addBig(options.showNowPlayingToast());
        // Additional Music Toast Enhanced options will be added to this list.
    }
}
