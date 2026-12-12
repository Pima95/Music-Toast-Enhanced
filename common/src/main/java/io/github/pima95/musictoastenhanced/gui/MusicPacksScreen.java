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
 * No resource-pack changes, filesystem scanning or importing. */
public final class MusicPacksScreen extends Screen {
    private static final String KEY = "options.musictoastenhanced.packs";
    private static final ResourceLocation SELECT = sprite("select");
    private static final ResourceLocation SELECT_HIGHLIGHTED = sprite("select_highlighted");
    private static final ResourceLocation UNSELECT = sprite("unselect");
    private static final ResourceLocation UNSELECT_HIGHLIGHTED = sprite("unselect_highlighted");
    private static final ResourceLocation MOVE_UP = sprite("move_up");
    private static final ResourceLocation MOVE_DOWN = sprite("move_down");

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.withDefaultNamespace("transferable_list/" + name);
    }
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
        int footer = height - 28;
        int listHeight = Math.max(0, footer - 30 - 34);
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
        g.drawCenteredString(font, Component.translatable("pack.available.title"),
                available.getX() + available.getWidth() / 2, 23, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("pack.selected.title"),
                selected.getX() + selected.getWidth() / 2, 23, 0xFFFFFFFF);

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
        private int iconX, iconY;
        PackEntry(boolean enabled) { this.enabled = enabled; }

        @Override public Component getNarration() {
            return Component.literal("Minecraft").append(" — ").append(Component.translatable(KEY + ".builtin"));
        }

        @Override public void render(GuiGraphics g, int index, int y, int x, int rowWidth, int rowHeight,
                int mouseX, int mouseY, boolean hovered, float delta) {
            iconX = x;
            iconY = y;
            g.pose().pushMatrix();
            try {
                g.pose().translate(x, y);
                g.pose().scale(2, 2);
                g.renderItem(ICON, 0, 0);
            } finally { g.pose().popMatrix(); }
            boolean iconHover = mouseX >= x && mouseX < x + 32 && mouseY >= y && mouseY < y + 32;
            if (iconHover || isFocused()) {
                g.fill(x, y, x + 32, y + 32, 0xA0000000);
                boolean transferHover = iconHover && (!enabled || mouseX < x + 16);
                g.blitSprite(RenderPipelines.GUI_TEXTURED,
                        enabled ? (transferHover ? UNSELECT_HIGHLIGHTED : UNSELECT)
                                : (transferHover ? SELECT_HIGHLIGHTED : SELECT), x, y, 32, 32);
                // Native order arrows occupy the right half of selected packs.
                // With only one entry they are decorative/inactive, never transfer it.
                if (enabled) {
                    g.blitSprite(RenderPipelines.GUI_TEXTURED, MOVE_UP, x, y, 32, 32);
                    g.blitSprite(RenderPipelines.GUI_TEXTURED, MOVE_DOWN, x, y, 32, 32);
                }
            }
            int textWidth = Math.max(0, rowWidth - 36);
            g.enableScissor(x + 35, y, x + 35 + textWidth, y + 32);
            try {
                g.drawString(font, Component.literal("Minecraft"), x + 35, y + 1, 0xFFFFFFFF);
                g.drawString(font, Component.translatable(KEY + ".builtin"), x + 35, y + 13, 0xFFD0D0D0);
            } finally { g.disableScissor(); }
        }

        @Override public boolean mouseClicked(double x, double y, int button) {
            if (button != 0) return false;
            boolean overIcon = x >= iconX && x < iconX + 32 && y >= iconY && y < iconY + 32;
            if (!overIcon) return super.mouseClicked(x, y, button);
            if (!enabled || x < iconX + 16) transfer(enabled);
            // Up/down are intentionally inactive until more packs exist.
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
