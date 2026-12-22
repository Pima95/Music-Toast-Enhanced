// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import io.github.pima95.musictoastenhanced.music.LocalTrackLibrary;
import io.github.pima95.musictoastenhanced.MusicToastEnhanced;
import net.minecraft.util.Util;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import io.github.pima95.musictoastenhanced.music.ImportedMedia;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** Resource-pack-style native lists backed exclusively by music preferences.
 * Reads local files without copying or registering audio resources. */
public final class MusicPacksScreen extends Screen {
    private static final String KEY = "options.musictoastenhanced.packs";
    // 26.1 does not bind item components until a world is loaded. On the title
    // screen, draw the *vanilla* source textures instead of constructing ItemStacks.
    // No PNGs are shipped in this mod; Minecraft supplies these files.
    private static final Identifier VANILLA_DISC = Identifier.withDefaultNamespace(
            "textures/item/music_disc_cat.png");
    private static final Identifier VANILLA_JUKEBOX_SIDE = Identifier.withDefaultNamespace(
            "textures/block/jukebox_side.png");
    private static final Identifier SELECT = sprite("select");
    private static final Identifier SELECT_HIGHLIGHTED = sprite("select_highlighted");
    private static final Identifier UNSELECT = sprite("unselect");
    private static final Identifier UNSELECT_HIGHLIGHTED = sprite("unselect_highlighted");
    private static final Identifier MOVE_UP = sprite("move_up");
    private static final Identifier MOVE_DOWN = sprite("move_down");
    private static final Identifier MOVE_UP_HIGHLIGHTED = sprite("move_up_highlighted");
    private static final Identifier MOVE_DOWN_HIGHLIGHTED = sprite("move_down_highlighted");

    private static Identifier sprite(String name) {
        return Identifier.withDefaultNamespace("transferable_list/" + name);
    }
    // Fallback icons are loaded as native textures, not ItemStacks. Using
    // ItemStack in GUI extraction caused a runtime crash on Minecraft 26.1.
    private final Screen parent;
    private final Path directory;
    private final List<String> order;
    private final LinkedHashMap<String, LocalTrackLibrary.Pack> catalog = new LinkedHashMap<>();
    private boolean scanError;
    private static final AtomicLong ICON_SEQUENCE = new AtomicLong();
    private final Map<String, Identifier> icons = new HashMap<>();
    private int vanillaIconWidth = 32, vanillaIconHeight = 32;
    private PackList available, selected;
    private Button openFolder, refreshButton, addUrlButton, deleteButton;
    private String deleteTarget;
    private final java.util.Set<String> registeredImports = new java.util.HashSet<>();
    private EditBox urlField;
    private String urlDraft = "";
    private Component importStatus = Component.empty();
    private boolean importFailed;
    private boolean importWasBusy;

    public MusicPacksScreen(Screen parent, Path directory) {
        super(Component.translatable(KEY + ".title"));
        this.parent = parent;
        this.directory = directory;
        order = new ArrayList<>(ToastPreferences.get(directory).musicPackOrder());
        scan();
        MusicToastEnhanced.LOGGER.info("Music pack screen constructed: {} local packs", catalog.size());
    }

    @Override protected void init() {
        MusicToastEnhanced.LOGGER.info("Music pack screen init() entered");
        int columnWidth = Math.min(200, (width - 20) / 2);
        int left = (width - columnWidth * 2 - 8) / 2;
        int footer = height - 28;
        // Reserve a footer row for the URL editor beneath Available, above existing buttons.
        int listHeight = Math.max(0, footer - 60 - 34);
        available = addRenderableWidget(new PackList(columnWidth, listHeight, left, false));
        selected = addRenderableWidget(new PackList(columnWidth, listHeight, left + columnWidth + 8, true));
        loadIcons();
        refreshLists();

        int urlY = footer - 48;
        int addWidth = Math.min(64, Math.max(40, columnWidth / 3));
        urlField = addRenderableWidget(new EditBox(font, left, urlY,
                Math.max(1, columnWidth - addWidth - 4), 20,
                Component.translatable(KEY + ".url")));
        urlField.setMaxLength(2048);
        urlField.setHint(Component.translatable(KEY + ".url.hint"));
        urlField.setResponder(value -> { urlDraft = value; updateAddUrl(); });
        urlField.setValue(urlDraft);
        urlField.moveCursorToStart(false);
        addUrlButton = addRenderableWidget(Button.builder(Component.translatable(KEY + ".add_url"), button -> {
            importLink();
        }).bounds(left + columnWidth - addWidth, urlY, addWidth, 20).build());
        updateAddUrl();
        addUrlButton.setTooltip(Tooltip.create(Component.translatable(KEY + ".add_url.hint")));

        deleteButton = addRenderableWidget(Button.builder(Component.translatable(KEY + ".delete_import"),
                button -> confirmDelete(deleteTarget))
                .bounds(left + columnWidth + 8, urlY, columnWidth, 20).build());
        deleteButton.setTooltip(Tooltip.create(Component.translatable(KEY + ".delete_import.hint")));
        updateDelete();

        openFolder = addRenderableWidget(Button.builder(Component.translatable(KEY + ".open_tracks"), b -> {
            try { Util.getPlatform().openPath(LocalTrackLibrary.directory(directory)); }
            catch (java.io.IOException | RuntimeException e) {
                MusicToastEnhanced.LOGGER.warn("Could not open tracks directory", e);
                scanError = true;
            }
        }).bounds(left, footer - 24, columnWidth, 20).build());
        openFolder.setTooltip(Tooltip.create(Component.translatable(KEY + ".open_tracks.hint")));
        refreshButton = addRenderableWidget(Button.builder(Component.translatable(KEY + ".refresh"), b -> {
            scan();
            loadIcons();
            refreshLists();
        }).bounds(left + columnWidth + 8, footer - 24, columnWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> {
            ToastPreferences.set(directory, ToastPreferences.get(directory).withMusicPacks(order));
            if (minecraft != null) io.github.pima95.musictoastenhanced.music.LocalPlayback.refresh(minecraft);
            onClose();
        }).bounds(left, footer, columnWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("options.musictoastenhanced.color.cancel"), b -> onClose())
                .bounds(left + columnWidth + 8, footer, columnWidth, 20).build());
        MusicToastEnhanced.LOGGER.info("Music pack screen initialized: {} local packs, {} selected",
                catalog.size(), order.size());
    }

    private void updateDelete() {
        if (deleteButton != null)
            deleteButton.active = deleteTarget != null && catalog.containsKey(deleteTarget)
                    && registeredImports.contains(deleteTarget)
                    && !io.github.pima95.musictoastenhanced.music.DirectMediaImport.busy();
    }

    private void confirmDelete(String id) {
        if (minecraft == null || !registeredImports.contains(id) || !catalog.containsKey(id)
                || io.github.pima95.musictoastenhanced.music.DirectMediaImport.busy()) return;
        var client = minecraft;
        Component item = Component.literal(catalog.get(id).title());
        client.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                try {
                    if (io.github.pima95.musictoastenhanced.music.DirectMediaImport.busy())
                        throw new java.io.IOException("Import in progress");
                    ImportedMedia.delete(directory, id);
                    order.remove(id);
                    var prefs = ToastPreferences.get(directory);
                    var saved = new ArrayList<>(prefs.musicPackOrder());
                    if (saved.remove(id)) {
                        ToastPreferences.set(directory, prefs.withMusicPacks(saved));
                        io.github.pima95.musictoastenhanced.music.LocalPlayback.refresh(client);
                    }
                    importFailed = false;
                    importStatus = Component.translatable(KEY + ".delete_import.success");
                } catch (java.io.IOException | RuntimeException e) {
                    importFailed = true;
                    importStatus = Component.translatable(KEY + ".delete_import.failed");
                    MusicToastEnhanced.LOGGER.warn("Could not remove imported music safely", e);
                }
                scan();
            }
            deleteTarget = null;
            client.setScreen(this);
        }, Component.translatable(KEY + ".delete_import.confirm_title"),
                Component.translatable(KEY + ".delete_import.confirm_body", item)));
    }

    private void updateAddUrl() {
        if (addUrlButton != null) {
            addUrlButton.active = !urlDraft.isBlank() && !io.github.pima95.musictoastenhanced.music.DirectMediaImport.busy();
            if (!addUrlButton.active && getFocused() == addUrlButton) setFocused(null);
        }
    }

    private void importLink() {
        if (minecraft == null) return;
        try { io.github.pima95.musictoastenhanced.music.SafeMediaUrl.parse(urlDraft); }
        catch (java.io.IOException e) {
            importFailed = true;
            importStatus = Component.translatable(KEY + ".url.invalid");
            return;
        }
        var client = minecraft;
        boolean started = io.github.pima95.musictoastenhanced.music.DirectMediaImport.start(urlDraft, directory,
                result -> client.execute(() -> {
                    importFailed = !result.ok();
                    importStatus = result.ok() ? Component.translatable(KEY + ".url.success")
                            : Component.translatable(KEY + ".url.error." + result.failure().name().toLowerCase(java.util.Locale.ROOT),
                                    result.httpStatus());
                    if (importFailed) MusicToastEnhanced.LOGGER.warn("Music URL import failed: category={}, HTTP={}, decoder={}",
                            result.failure(), result.httpStatus(), result.decoderDiagnostic());
                    else MusicToastEnhanced.LOGGER.info("Music URL import completed");
                    if (client.screen == this) {
                        if (getFocused() == addUrlButton) setFocused(null);
                        if (result.ok()) { urlField.setValue(""); scan(); loadIcons(); refreshLists(); }
                        importWasBusy = false;
                        updateAddUrl();
                    }
                }));
        if (started) {
            importFailed = false;
            importStatus = Component.translatable(KEY + ".url.importing");
            importWasBusy = true;
            updateAddUrl();
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        boolean result = super.mouseClicked(event, doubleClick);
        // Screen assigns focus after the click callback, so clear it here, not in onPress.
        if (event.button() == 0 && (getFocused() == openFolder || getFocused() == refreshButton || getFocused() == addUrlButton || getFocused() == deleteButton)) {
            setFocused(null);
        }
        return result;
    }

    private void scan() {
        try {
            var packs = LocalTrackLibrary.scan(directory);
            catalog.clear();
            registeredImports.clear();
            for (var pack : packs) {
                catalog.put(pack.id(), pack);
                if (ImportedMedia.registered(directory, pack.id())) registeredImports.add(pack.id());
            }
            scanError = false;
        } catch (java.io.IOException | SecurityException e) {
            // Keep the last successful catalog and the saved selection on read failure.
            scanError = true;
            MusicToastEnhanced.LOGGER.warn("Could not scan local tracks directory", e);
        }
    }

    private void releaseIcons() {
        if (minecraft != null) for (var id : icons.values()) minecraft.getTextureManager().release(id);
        icons.clear();
    }

    private void loadIcons() {
        releaseIcons();
        // Optional diagnostic switch: isolate custom GPU texture uploads from playback.
        if (minecraft == null || Boolean.getBoolean("musictoastenhanced.disablePackIcons")) return;
        // Read Mojang's original pack.png exactly as a resource-pack icon.
        // Do not downsample or reconstruct the image in PackIconImage.
        try {
            var supplier = minecraft.getVanillaPackResources().getRootResource("pack.png");
            if (supplier != null) try (var in = supplier.get()) {
                NativeImage image = NativeImage.read(in);
                DynamicTexture texture = null;
                try {
                    vanillaIconWidth = image.getWidth();
                    vanillaIconHeight = image.getHeight();
                    var id = Identifier.fromNamespaceAndPath(MusicToastEnhanced.MOD_ID,
                            "vanilla_pack_icon/" + ICON_SEQUENCE.incrementAndGet());
                    texture = new DynamicTexture(() -> id.toString(), image);
                    minecraft.getTextureManager().register(id, texture);
                    icons.put(LocalTrackLibrary.MINECRAFT, id);
                } catch (RuntimeException e) {
                    if (texture != null) texture.close(); else image.close();
                    throw e;
                }
            }
        } catch (java.io.IOException | RuntimeException e) {
            MusicToastEnhanced.LOGGER.warn("Could not load original vanilla pack icon", e);
        }
        int loaded = 0;
        for (var pack : catalog.values()) {
            if (loaded >= 128) break;
            if (pack.icon() == null) continue;
            try {
                int[] pixels = PackIconImage.decode(pack.icon().readIcon());
                var id = Identifier.fromNamespaceAndPath(MusicToastEnhanced.MOD_ID,
                        "local_pack_icon/" + ICON_SEQUENCE.incrementAndGet());
                NativeImage image = new NativeImage(PackIconImage.SIDE, PackIconImage.SIDE, false);
                DynamicTexture texture = null;
                try {
                    for (int y = 0; y < PackIconImage.SIDE; y++) for (int x = 0; x < PackIconImage.SIDE; x++)
                        image.setPixel(x, y, pixels[y * PackIconImage.SIDE + x]);
                    texture = new DynamicTexture(() -> id.toString(), image);
                    minecraft.getTextureManager().register(id, texture);
                    icons.put(pack.id(), id);
                    loaded++;
                } catch (RuntimeException e) {
                    if (texture != null) texture.close(); else image.close();
                    throw e;
                }
            } catch (java.io.IOException | RuntimeException e) {
                MusicToastEnhanced.LOGGER.warn("Could not load music pack icon: {}", pack.id(), e);
            }
        }
    }

    @Override public void removed() {
        releaseIcons();
        super.removed();
    }

    private boolean exists(String id) {
        return LocalTrackLibrary.MINECRAFT.equals(id) || catalog.containsKey(id);
    }

    private void refreshLists() {
        double availableScroll = available.scrollAmount();
        double selectedScroll = selected.scrollAmount();
        deleteTarget = null;
        available.setSelected(null);
        selected.setSelected(null);
        var all = new ArrayList<String>();
        all.add(LocalTrackLibrary.MINECRAFT);
        all.addAll(catalog.keySet());
        available.replaceEntries(all.stream().filter(id -> !order.contains(id)).map(id -> new PackEntry(id, false)).toList());
        // Retain unavailable selected IDs: a temporarily missing disk/folder does not erase the preference.
        selected.replaceEntries(order.stream().map(id -> new PackEntry(id, true)).toList());
        // Retain independent scroll positions, clamped to the new list lengths.
        available.setScrollAmount(availableScroll);
        selected.setScrollAmount(selectedScroll);
        updateDelete();
    }

    private void transfer(String id, boolean fromSelected) {
        if (fromSelected) order.remove(id);
        else if (exists(id) && !order.contains(id)) order.add(id);
        refreshLists();
    }

    private boolean canMove(String id, int step) {
        int i = order.indexOf(id);
        return i >= 0 && i + step >= 0 && i + step < order.size();
    }

    private void move(String id, int step) {
        if (!canMove(id, step)) return;
        java.util.Collections.swap(order, order.indexOf(id), order.indexOf(id) + step);
        refreshLists();
    }

    @Override public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        boolean busy = io.github.pima95.musictoastenhanced.music.DirectMediaImport.busy();
        if (importWasBusy && !busy) {
            scan(); loadIcons(); refreshLists();
        }
        importWasBusy = busy;
        updateAddUrl();
        if (getFocused() == available && available.getSelected() != null)
            deleteTarget = available.getSelected().id;
        else if (getFocused() == selected && selected.getSelected() != null)
            deleteTarget = selected.getSelected().id;
        updateDelete();
        super.extractRenderState(g, mouseX, mouseY, delta);
        g.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
        g.centeredText(font, Component.translatable("pack.available.title"),
                available.getX() + available.getWidth() / 2, 23, 0xFFFFFFFF);
        g.centeredText(font, Component.translatable("pack.selected.title"),
                selected.getX() + selected.getWidth() / 2, 23, 0xFFFFFFFF);
        if (scanError) g.centeredText(font, Component.translatable(KEY + ".scan_error"),
                width / 2, height - 87, 0xFFFF7777);
        else if (busy || !importStatus.getString().isBlank()) {
            Component status = busy ? Component.translatable(KEY + ".url.importing") : importStatus;
            g.centeredText(font, font.plainSubstrByWidth(status.getString(), width - 12),
                    width / 2, height - 87, importFailed ? 0xFFFF7777 : 0xFFD0D0D0);
        }
    }

    private final class PackList extends ObjectSelectionList<PackEntry> {
        PackList(int w, int h, int x, boolean enabled) {
            super(MusicPacksScreen.this.minecraft, w, h, 34, 36);
            setX(x);
            centerListVertically = false;
        }
        // Like vanilla TransferableSelectionList, the scrollbar belongs to this
        // narrow column, not to the default full-width selection-list geometry.
        // Keep the entire scrollbar inside the widget's mouse hit rectangle.
        @Override protected int scrollBarX() { return getX() + getWidth() - SCROLLBAR_WIDTH; }

        // Entries are centered by AbstractSelectionList; reserve a real gutter
        // on both sides so text/selection highlights cannot cover the scrollbar.
        @Override public int getRowWidth() { return Math.max(1, getWidth() - 2 * (SCROLLBAR_WIDTH + 2)); }
    }

    /** Pixel-aligned chain badge; no generated image or external texture. */
    private static void drawLinkBadge(GuiGraphicsExtractor g, int x, int y) {
        String[] pixels = {
                ".....####.",
                "....#....#",
                "...#.....#",
                "...#...##.",
                "....#.#...",
                "...#.#....",
                ".##...#...",
                "#.....#...",
                "#....#....",
                ".####....."
        };
        g.fill(x, y, x + 12, y + 12, 0xFF202830);
        for (int row = 0; row < pixels.length; row++)
            for (int col = 0; col < pixels[row].length(); col++)
                if (pixels[row].charAt(col) == '#')
                    g.fill(x + col + 1, y + row + 1, x + col + 2, y + row + 2, 0xFF9DE8FF);
    }

    private final class PackEntry extends ObjectSelectionList.Entry<PackEntry> {
        private final String id;
        private final boolean enabled;
        private int iconX, iconY;
        PackEntry(String id, boolean enabled) { this.id = id; this.enabled = enabled; }

        private boolean builtin() { return LocalTrackLibrary.MINECRAFT.equals(id); }
        private LocalTrackLibrary.Pack pack() { return catalog.get(id); }
        private Component name() {
            if (builtin()) return Component.literal("Minecraft");
            if (pack() != null) return Component.literal(pack().title());
            return Component.literal(id.substring(id.indexOf(':') + 1));
        }
        private Component description() {
            if (builtin()) return Component.translatable(KEY + ".builtin");
            if (pack() == null) return Component.translatable(KEY + ".missing");
            if (enabled && ToastPreferences.get(directory).musicPackOrder().contains(id)) {
                var status = io.github.pima95.musictoastenhanced.music.LocalPlayback.status(id);
                if (status != null) {
                    if (status.preparing()) return Component.translatable(KEY + ".preparing");
                    if (status.failed() > 0) return Component.translatable(KEY + ".playable", status.playable(), status.total());
                } else if (io.github.pima95.musictoastenhanced.music.LocalPlayback.preparing()) {
                    return Component.translatable(KEY + ".preparing");
                }
            }
            if (ImportedMedia.isImported(id))
                return pack().folder() ? Component.translatable(KEY + ".imported_count", pack().tracks().size())
                        : Component.translatable(KEY + ".imported_single");
            return pack().folder() ? Component.translatable(KEY + ".count", pack().tracks().size())
                    : Component.translatable(KEY + ".single");
        }

        @Override public Component getNarration() {
            return name().copy().append(" — ").append(description());
        }

        @Override public void extractContent(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean hovered, float delta) {
            int x = getContentX(), y = getContentY(), rowWidth = getContentWidth();
            iconX = x;
            iconY = y;
            Identifier icon = icons.get(id);
            if (icon != null) {
                if (builtin()) {
                    g.blit(RenderPipelines.GUI_TEXTURED, icon, x, y, 0.0F, 0.0F, 32, 32,
                            vanillaIconWidth, vanillaIconHeight, vanillaIconWidth, vanillaIconHeight);
                } else g.blit(RenderPipelines.GUI_TEXTURED, icon, x, y, 0.0F, 0.0F, 32, 32, 32, 32);
            } else {
                // ItemStack is unsafe in menus before a world is loaded on 26.x
                // ("Components not bound yet"). Use Minecraft's own item/block
                // textures: same vanilla artwork, no custom assets or item models.
                boolean folder = !builtin() && pack() != null && pack().folder();
                // The original files are 16x16; the blit source region must
                // also be 16x16, otherwise a 32x32 region repeats each icon 2x2.
                Identifier vanillaTexture = folder ? VANILLA_JUKEBOX_SIDE : VANILLA_DISC;
                g.blit(RenderPipelines.GUI_TEXTURED, vanillaTexture,
                        x, y, 0.0F, 0.0F, 32, 32, 16, 16, 16, 16);
            }
            boolean iconHover = mouseX >= x && mouseX < x + 32 && mouseY >= y && mouseY < y + 32;
            if (iconHover || isFocused()) {
                g.fill(x, y, x + 32, y + 32, 0xA0000000);
                boolean transferHover = iconHover && (!enabled || mouseX < x + 16);
                g.blitSprite(RenderPipelines.GUI_TEXTURED,
                        enabled ? (transferHover ? UNSELECT_HIGHLIGHTED : UNSELECT)
                                : (transferHover ? SELECT_HIGHLIGHTED : SELECT), x, y, 32, 32);
                if (enabled) {
                    boolean right = iconHover && mouseX >= x + 16;
                    g.blitSprite(RenderPipelines.GUI_TEXTURED, right && mouseY < y + 16 && canMove(id, -1)
                            ? MOVE_UP_HIGHLIGHTED : MOVE_UP, x, y, 32, 32);
                    g.blitSprite(RenderPipelines.GUI_TEXTURED, right && mouseY >= y + 16 && canMove(id, 1)
                            ? MOVE_DOWN_HIGHLIGHTED : MOVE_DOWN, x, y, 32, 32);
                }
            }
            // Keep the transfer/reorder arrows unobstructed while hovering.
            if (ImportedMedia.isImported(id) && !iconHover && !isFocused())
                drawLinkBadge(g, x + 20, y + 20);
            int textWidth = Math.max(0, rowWidth - 36);
            g.enableScissor(x + 35, y, x + 35 + textWidth, y + 32);
            try {
                g.text(font, name(), x + 35, y + 1, exists(id) ? 0xFFFFFFFF : 0xFFFF7777);
                var status = io.github.pima95.musictoastenhanced.music.LocalPlayback.status(id);
                boolean failed = enabled && status != null && !status.preparing() && status.failed() > 0;
                g.text(font, description(), x + 35, y + 13, failed ? 0xFFFFAA66 : 0xFFD0D0D0);
            } finally { g.disableScissor(); }
            var status = io.github.pima95.musictoastenhanced.music.LocalPlayback.status(id);
            if (hovered && mouseX >= x + 35 && enabled && status != null && status.failed() > 0) {
                g.setTooltipForNextFrame(Component.literal(status.error()), mouseX, mouseY);
            }
        }

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            double x = event.x(), y = event.y();
            if (event.button() != 0) return false;
            boolean overIcon = x >= iconX && x < iconX + 32 && y >= iconY && y < iconY + 32;
            if (!overIcon) {
                deleteTarget = id;
                if (enabled) selected.setSelected(this);
                else available.setSelected(this);
                updateDelete();
                return true;
            }
            if (!enabled || x < iconX + 16) transfer(id, enabled);
            else move(id, y < iconY + 16 ? -1 : 1);
            return true;
        }

        @Override public boolean keyPressed(KeyEvent event) {
            int key = event.key();
            if (key == GLFW.GLFW_KEY_DELETE && registeredImports.contains(id)) {
                confirmDelete(id);
                return true;
            }
            if (key != GLFW.GLFW_KEY_ENTER && key != GLFW.GLFW_KEY_KP_ENTER && key != GLFW.GLFW_KEY_SPACE)
                return false;
            transfer(id, enabled);
            return true;
        }
    }
}
