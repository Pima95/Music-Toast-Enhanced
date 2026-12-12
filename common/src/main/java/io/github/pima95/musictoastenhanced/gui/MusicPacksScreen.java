// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import java.nio.file.Path;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** UI-only first stage of a music library. Playback and file import are deliberately deferred. */
public final class MusicPacksScreen extends Screen {
    private static final String KEY = "options.musictoastenhanced.packs";
    private final Screen parent;
    private final Path directory;
    private boolean minecraftEnabled;

    public MusicPacksScreen(Screen parent, Path directory) {
        super(Component.translatable(KEY + ".title"));
        this.parent = parent;
        this.directory = directory;
        minecraftEnabled = ToastPreferences.get(directory).minecraftPackEnabled();
    }

    @Override protected void init() {
        int panelWidth = Math.min(310, width - 16);
        int x = (width - panelWidth) / 2;
        int toggleWidth = 76;
        addRenderableWidget(Button.builder(toggleLabel(), b -> {
            minecraftEnabled = !minecraftEnabled;
            b.setMessage(toggleLabel());
        }).bounds(x + panelWidth - toggleWidth - 5, 39, toggleWidth, 20).build());

        int half = (panelWidth - 4) / 2;
        int footer = height - 24;
        Button addSongs = addRenderableWidget(Button.builder(Component.translatable(KEY + ".add_songs"), b -> {})
                .bounds(x, footer - 24, half, 20).build());
        Button addFolder = addRenderableWidget(Button.builder(Component.translatable(KEY + ".add_folder"), b -> {})
                .bounds(x + half + 4, footer - 24, half, 20).build());
        addSongs.active = false;
        addFolder.active = false;
        addSongs.setTooltip(Tooltip.create(Component.translatable(KEY + ".pending")));
        addFolder.setTooltip(Tooltip.create(Component.translatable(KEY + ".pending")));

        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> {
            ToastPreferences.set(directory, ToastPreferences.get(directory).withMinecraftPackEnabled(minecraftEnabled));
            onClose();
        }).bounds(x, footer, half, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("options.musictoastenhanced.color.cancel"), b -> onClose())
                .bounds(x + half + 4, footer, half, 20).build());
    }

    private Component toggleLabel() {
        return Component.translatable(minecraftEnabled ? "options.on" : "options.off");
    }

    @Override public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // Draw the panel after the normal screen background, before the toggle is redrawn.
        super.render(g, mouseX, mouseY, delta);
        int panelWidth = Math.min(310, width - 16);
        int x = (width - panelWidth) / 2;
        g.drawCenteredString(font, title, width / 2, 8, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable(KEY + ".available"), width / 2, 23, 0xFFB0B0B0);
        // Keep the row background outside the native toggle's rectangle.
        int toggleX = x + panelWidth - 81;
        g.fill(x, 35, toggleX - 2, 63, 0xFF202420);
        g.renderOutline(x, 35, toggleX - x - 2, 28, 0xFF606860);
        g.drawString(font, Component.literal("Minecraft"), x + 7, 40, 0xFFFFFFFF);
        g.drawString(font, Component.translatable(KEY + ".builtin"), x + 7, 51, 0xFFB0B0B0);
        g.drawCenteredString(font, Component.translatable(KEY + ".empty"), width / 2, 78, 0xFFB0B0B0);
        if (height >= 144)
            g.drawCenteredString(font, Component.translatable(KEY + ".pending"), width / 2, height - 62, 0xFFE0C789);
    }
}
