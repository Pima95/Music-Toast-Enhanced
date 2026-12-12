// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/** Resource-pack-style native lists backed exclusively by music preferences.
 * No resource-pack changes, filesystem scanning, importing or audio filtering. */
public final class MusicPacksScreen extends Screen {
    private static final String KEY = "options.musictoastenhanced.packs";
    private static final ResourceLocation SELECT = ResourceLocation.withDefaultNamespace("pack_list/select");
    private static final ResourceLocation UNSELECT = ResourceLocation.withDefaultNamespace("pack_list/unselect");
    private static final ItemStack ICON = new ItemStack(Items.MUSIC_DISC_CAT);
    private final Screen parent;
    private final Path directory;
    private boolean minecraftEnabled;
    private PackList available, selected;

    public MusicPacksScreen(Screen parent, Path directory) {
        super(Component.translatable(KEY + ".title"));
        this.parent = parent;
        this.directory = directory;
        minecraftEnabled = ToastPreferences.get(directory).minecraftPackEnabled();
    }

    @Override protected void init() {
        int columnWidth = Math.min(200, (width - 20) / 2);
        int left = (width - columnWidth * 2 - 8) / 2;
        int footer = height - 24;
        int listHeight = Math.max(36, footer - 50 - 34);
        available = addRenderableWidget(new PackList(columnWidth, listHeight, left, false));
        selected = addRenderableWidget(new PackList(columnWidth, listHeight, left + columnWidth + 8, true));
        refreshLists();

        Button addSongs = addRenderableWidget(Button.builder(Component.translatable(KEY + ".add_songs"), b -> {})
                .bounds(left, footer - 24, columnWidth, 20).build());
        Button addFolder = addRenderableWidget(Button.builder(Component.translatable(KEY + ".add_folder"), b -> {})
                .bounds(left + columnWidth + 8, footer - 24, columnWidth, 20).build());
        addSongs.active = false;
        addFolder.active = false;
        addSongs.setTooltip(Tooltip.create(Component.translatable(KEY + ".pending")));
        addFolder.setTooltip(Tooltip.create(Component.translatable(KEY + ".pending")));
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> {
            ToastPreferences.set(directory, ToastPreferences.get(directory).withMinecraftPackEnabled(minecraftEnabled));
            onClose();
        }).bounds(left, footer, columnWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("options.musictoastenhanced.color.cancel"), b -> onClose())
                .bounds(left + columnWidth + 8, footer, columnWidth, 20).build());
    }

    private void refreshLists() {
        available.setSelected(null);
        selected.setSelected(null);
        available.replaceEntries(minecraftEnabled ? List.of() : List.of(new PackEntry(false)));
        selected.replaceEntries(minecraftEnabled ? List.of(new PackEntry(true)) : List.of());
    }

    private void transfer(boolean fromSelected) {
        if (minecraftEnabled != fromSelected) return;
        minecraftEnabled = !fromSelected;
        refreshLists();
    }

    @Override public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, title, width / 2, 8, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("pack.available"),
                available.getX() + available.getWidth() / 2, 23, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("pack.selected"),
                selected.getX() + selected.getWidth() / 2, 23, 0xFFFFFFFF);
        if (height >= 144)
            g.drawCenteredString(font, Component.translatable(KEY + ".pending"), width / 2, height - 61, 0xFFB0B0B0);
    }

    private final class PackList extends ObjectSelectionList<PackEntry> {
        PackList(int w, int h, int x, boolean enabled) {
            super(MusicPacksScreen.this.minecraft, w, h, 34, 36);
            setX(x);
            centerListVertically = false;
        }
        @Override public int getRowWidth() { return Math.max(1, getWidth() - 8); }
    }

    private final class PackEntry extends ObjectSelectionList.Entry<PackEntry> {
        private final boolean enabled;
        PackEntry(boolean enabled) { this.enabled = enabled; }

        @Override public Component getNarration() {
            return Component.literal("Minecraft").append(" — ").append(Component.translatable(KEY + ".builtin"));
        }

        @Override public void render(GuiGraphics g, int index, int y, int x, int rowWidth, int rowHeight,
                int mouseX, int mouseY, boolean hovered, float delta) {
            g.pose().pushMatrix();
            try {
                g.pose().translate(x, y);
                g.pose().scale(2, 2);
                g.renderItem(ICON, 0, 0);
            } finally { g.pose().popMatrix(); }
            if (hovered || isFocused()) {
                g.fill(x, y, x + 32, y + 32, 0xA0000000);
                g.blitSprite(RenderPipelines.GUI_TEXTURED, enabled ? UNSELECT : SELECT, x, y, 32, 32);
            }
            int textWidth = Math.max(0, rowWidth - 36);
            g.enableScissor(x + 35, y, x + 35 + textWidth, y + 32);
            try {
                g.drawString(font, Component.literal("Minecraft"), x + 35, y + 1, 0xFFFFFFFF);
                g.drawString(font, Component.translatable(KEY + ".builtin"), x + 35, y + 13, 0xFF808080);
            } finally { g.disableScissor(); }
        }

        @Override public boolean mouseClicked(double x, double y, int button) {
            if (button != 0) return false;
            transfer(enabled);
            return true;
        }

        @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
            if (key != GLFW.GLFW_KEY_ENTER && key != GLFW.GLFW_KEY_KP_ENTER && key != GLFW.GLFW_KEY_SPACE)
                return false;
            transfer(enabled);
            return true;
        }
    }
}
