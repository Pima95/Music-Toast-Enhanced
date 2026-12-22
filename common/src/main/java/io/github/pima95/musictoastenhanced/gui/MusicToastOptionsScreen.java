// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.AbstractWidget;
import java.util.List;
import java.util.Locale;
import java.nio.file.Path;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;

/** Native options list and footer; the existing vanilla option remains the source of truth. */
public final class MusicToastOptionsScreen extends OptionsSubScreen {
    private Button colorButton;

    void refreshColorLabel() {
        if (colorButton != null && minecraft != null) colorButton.setMessage(Component.translatable("options.musictoastenhanced.color",
                AccentPalette.hex(ToastPreferences.get(minecraft.gameDirectory.toPath()).accent())));
    }
    public MusicToastOptionsScreen(Screen parent, Options options) {
        super(parent, options, Component.translatable("options.musictoastenhanced.title"));
    }

    @Override
    protected void addOptions() {
        list.addBig(options.musicToast());
        if (minecraft == null) return;
        Path directory = minecraft.gameDirectory.toPath();
        var prefs = ToastPreferences.get(directory);
        Button position = Button.builder(positionLabel(prefs.corner()), button -> {
            var current = ToastPreferences.get(directory);
            var next = current.corner().next();
            ToastPreferences.set(directory, current.withCorner(next));
            button.setMessage(positionLabel(next));
        }).width(150).build();
        Button size = Button.builder(sizeLabel(prefs.size()), button -> {
            var current = ToastPreferences.get(directory);
            var next = current.size().next();
            ToastPreferences.set(directory, current.withSize(next));
            button.setMessage(sizeLabel(next));
        }).width(150).build();

        Button inventory = Button.builder(inventoryLabel(prefs.inventory()), button -> {
            var current = ToastPreferences.get(directory);
            ToastPreferences.set(directory, current.withInventory(!current.inventory()));
            button.setMessage(inventoryLabel(!current.inventory()));
        }).width(150).build();
        colorButton = Button.builder(Component.translatable("options.musictoastenhanced.color",
                AccentPalette.hex(prefs.accent())), button -> {
            options.save();
            minecraft.setScreen(new ToastColorScreen(this, directory));
        }).width(150).build();
        // 26.x: keep the music pack action in its own options-list row. The
        // paired (right-column) widget was not being activated on either loader.
        // Do not change the working colour picker or the music-pack screen.
        Button packs = Button.builder(Component.translatable("options.musictoastenhanced.packs"), button -> {
            io.github.pima95.musictoastenhanced.MusicToastEnhanced.LOGGER.info("Opening music pack settings (26.1 series)");
            options.save();
            minecraft.setScreen(new MusicPacksScreen(this, directory));
        }).width(150).build();
        Button shuffle = Button.builder(shuffleLabel(prefs.shuffle()), button -> {
            var current = ToastPreferences.get(directory);
            ToastPreferences.set(directory, current.withShuffle(!current.shuffle()));
            button.setMessage(shuffleLabel(!current.shuffle()));
        }).width(150).build();
        shuffle.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                Component.translatable("options.musictoastenhanced.shuffle.hint")));
        Button titleToast = Button.builder(toggleLabel("titleToast", prefs.titleToast()), button -> {
            var current = ToastPreferences.get(directory);
            ToastPreferences.set(directory, current.withTitleToast(!current.titleToast()));
            button.setMessage(toggleLabel("titleToast", !current.titleToast()));
        }).width(150).build();
        Button gameplayToast = Button.builder(toggleLabel("gameplayToast", prefs.gameplayToast()), button -> {
            var current = ToastPreferences.get(directory);
            ToastPreferences.set(directory, current.withGameplayToast(!current.gameplayToast()));
            button.setMessage(toggleLabel("gameplayToast", !current.gameplayToast()));
        }).width(150).build();
        list.addSmall(List.<AbstractWidget>of(titleToast, gameplayToast));
        list.addSmall(List.<AbstractWidget>of(inventory, shuffle));
        list.addSmall(List.<AbstractWidget>of(position, size));
        list.addSmall(List.<AbstractWidget>of(colorButton));
        list.addBig(packs);
    }

    private static Component toggleLabel(String key, boolean enabled) {
        return Component.translatable("options.musictoastenhanced." + key,
                Component.translatable(enabled ? "options.on" : "options.off"));
    }

    private static Component shuffleLabel(boolean enabled) {
        return Component.translatable("options.musictoastenhanced.shuffle",
                Component.translatable(enabled ? "options.on" : "options.off"));
    }

    private static Component inventoryLabel(boolean enabled) {
        return Component.translatable("options.musictoastenhanced.inventory",
                Component.translatable(enabled ? "options.on" : "options.off"));
    }

    private static Component positionLabel(ToastPreferences.Corner corner) {
        return Component.translatable("options.musictoastenhanced.position",
                Component.translatable("options.musictoastenhanced.position." + corner.name().toLowerCase(Locale.ROOT)));
    }
    private static Component sizeLabel(ToastPreferences.Size size) {
        return Component.translatable("options.musictoastenhanced.size",
                Component.translatable("options.musictoastenhanced.size." + size.name().toLowerCase(Locale.ROOT)));
    }
}
