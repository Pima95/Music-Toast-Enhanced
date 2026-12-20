// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Native style HSV selection plane plus exact 0..255 RGB sliders. Save only on Done. */
public final class ToastColorScreen extends Screen {
    private final Screen parent;
    private final Path directory;
    private int rgb;
    private float hue, saturation, brightness;
    private int left, top, panelWidth, previewY;
    private ColorSlider[] channels;
    private ColorSlider hueSlider;
    private ColorPlane plane;
    private EditBox hexField;
    private Button done, saveColor, deleteColor, previousPage, nextPage;
    private SavedColorButton[] savedButtons;
    private int savedPage;
    private int savedY;
    private static final int SWATCH_SIZE = 17;
    private static final int SWATCH_GAP = 3;
    private static final int SAVED_BUTTON_WIDTH = SWATCH_SIZE;
    private boolean syncingHex;
    private String hexDraft;
    private int presetY;
    private static final List<Integer> PRESETS = AccentPalette.PRESETS;
    private static final String[] PRESET_NAMES = {"red","orange","gold","cyan","blue","purple","pink"};

    public ToastColorScreen(Screen parent, Path directory) {
        super(Component.translatable("options.musictoastenhanced.color.title"));
        this.parent = parent; this.directory = directory;
        rgb = ToastPreferences.get(directory).accent();
        updateHsv(false);
        hexDraft = AccentPalette.hex(rgb);
    }
    private void updateHsv(boolean keepHue) {
        float[] hsv = AccentPalette.hsv(rgb);
        if (!keepHue || hsv[1] > 0 && hsv[2] > 0) hue = hsv[0];
        saturation = hsv[1]; brightness = hsv[2];
    }
    private void setRgb(int selected) { rgb = selected & 0xFFFFFF; updateHsv(true); sync(); }
    private void setHsv(float h, float s, float b) {
        hue = h; saturation = s; brightness = b;
        rgb = AccentPalette.hsv(h, s, b); sync();
    }
    private void sync() {
        if (channels != null) for (var slider : channels) slider.syncValue();
        if (hueSlider != null) hueSlider.syncValue();
        hexDraft = AccentPalette.hex(rgb);
        if (hexField != null) {
            syncingHex = true;
            try { hexField.setValue(hexDraft); }
            finally { syncingHex = false; }
        }
        validateHex();
    }

    private void hexChanged(String value) {
        if (syncingHex) return;
        hexDraft = value;
        if (AccentPalette.validHex(value)) {
            rgb = AccentPalette.parse(value);
            updateHsv(true);
            // Do not write back to the edit box: preserve its cursor and selection.
            if (channels != null) for (var slider : channels) slider.syncValue();
            if (hueSlider != null) hueSlider.syncValue();
        }
        validateHex();
    }

    private void validateHex() {
        boolean valid = AccentPalette.validHex(hexDraft);
        if (hexField != null) hexField.setTextColor(valid ? 0xFFE0E0E0 : 0xFFFF7777);
        if (done != null) done.active = valid;
        refreshSavedColors();
    }
    @Override protected void init() {
        // Drop references to widgets from the preceding init/resize.
        hexField = null; done = null; saveColor = null; deleteColor = null;
        savedButtons = null; previousPage = null; nextPage = null;
        panelWidth = Math.min(300, width - 12);
        left = (width - panelWidth) / 2;
        top = height < 230 ? 16 : 24;
        int footer = height - 24;
        int rgbWidth = (panelWidth - 8) / 2;
        int planeHeight = Math.max(20, Math.min(82, footer - top - 106));
        int planeWidth = panelWidth - rgbWidth - 8;
        plane = addRenderableWidget(new ColorPlane(left, top, planeWidth, planeHeight));
        hueSlider = addRenderableWidget(new ColorSlider(left, top + planeHeight + 3, planeWidth, 20, -1));
        channels = new ColorSlider[3];
        int stride = height < 230 ? 20 : 22;
        for (int i = 0; i < 3; i++)
            channels[i] = addRenderableWidget(new ColorSlider(left + planeWidth + 8, top + i * stride, rgbWidth, 20, i));
        previewY = Math.max(top + 2 * stride + 20, top + planeHeight + 25) + 3;
        // Full-width preview row: textured swatch, editable HEX and progress sample.
        int hexWidth = Math.min(82, Math.max(60, panelWidth / 3));
        hexField = addRenderableWidget(new EditBox(font, left + 27, previewY + 2, hexWidth, 20,
                Component.translatable("options.musictoastenhanced.color.hex")));
        hexField.setMaxLength(7);
        // EditBox no longer exposes setFilter; validate the bounded draft before applying.
        // Populate after the widget, limit and responder are installed.
        hexField.setResponder(this::hexChanged);
        syncingHex = true;
        try {
            if (hexDraft == null) hexDraft = AccentPalette.hex(rgb);
            hexField.setValue(hexDraft);
            hexField.moveCursorToStart(false);
        } finally { syncingHex = false; }
        hexField.setTooltip(Tooltip.create(Component.translatable("options.musictoastenhanced.color.hex.hint")));
        presetY = previewY + 27;
        int resetWidth = Math.min(100, Math.max(60, panelWidth - 140));
        int available = panelWidth - resetWidth - 6;
        int swatchWidth = Math.min(SWATCH_SIZE, Math.max(1, (available - 6 * SWATCH_GAP) / PRESETS.size()));
        int presetGap = Math.max(0, Math.min(8, (available - swatchWidth * PRESETS.size()) / 6));
        int presetSpan = swatchWidth * PRESETS.size() + presetGap * 6;
        int presetStart = left + Math.max(0, (available - presetSpan) / 2);
        for (int i = 0; i < PRESETS.size(); i++) {
            int x = presetStart + i * (swatchWidth + presetGap);
            addRenderableWidget(new PresetButton(x, presetY, swatchWidth, 20, PRESETS.get(i), PRESET_NAMES[i]));
        }
        addRenderableWidget(Button.builder(Component.translatable("options.musictoastenhanced.color.reset"), b -> {
            rgb = AccentPalette.DEFAULT; updateHsv(false); sync();
        }).bounds(left + available + 6, presetY, resetWidth, 20).build());
        savedY = presetY + 22;
        int actionWidth = Math.min(68, Math.max(45, panelWidth / 5));
        int navWidth = 16;
        int paletteWidth = panelWidth - 2 * actionWidth - 2 * navWidth - 12;
        int slots = Math.max(1, (paletteWidth + SWATCH_GAP) / (SAVED_BUTTON_WIDTH + SWATCH_GAP));
        int cursor = left;
        previousPage = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            savedPage--; refreshSavedColors();
        }).bounds(cursor, savedY, navWidth, 20).build());
        cursor += navWidth + 2;
        savedButtons = new SavedColorButton[slots];
        for (int i = 0; i < slots; i++) {
            savedButtons[i] = addRenderableWidget(new SavedColorButton(cursor, savedY));
            cursor += SAVED_BUTTON_WIDTH + SWATCH_GAP;
        }
        nextPage = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            savedPage++; refreshSavedColors();
        }).bounds(cursor, savedY, navWidth, 20).build());
        int actionsX = left + panelWidth - 2 * actionWidth - 2;
        saveColor = addRenderableWidget(Button.builder(Component.translatable("options.musictoastenhanced.color.save"),
                b -> savePersonalColor()).bounds(actionsX, savedY, actionWidth, 20).build());
        deleteColor = addRenderableWidget(Button.builder(Component.translatable("options.musictoastenhanced.color.delete"),
                b -> deletePersonalColor()).bounds(actionsX + actionWidth + 2, savedY, actionWidth, 20).build());
        saveColor.setTooltip(Tooltip.create(Component.translatable("options.musictoastenhanced.color.save.hint")));
        deleteColor.setTooltip(Tooltip.create(Component.translatable("options.musictoastenhanced.color.delete.hint")));
        int buttonWidth = (panelWidth - 4) / 2;
        done = addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> {
            if (!AccentPalette.validHex(hexDraft)) return;
            ToastPreferences.set(directory, ToastPreferences.get(directory).withAccent(rgb));
            onClose();
        }).bounds(left, footer, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("options.musictoastenhanced.color.cancel"), b -> onClose())
                .bounds(left + buttonWidth + 4, footer, buttonWidth, 20).build());
        validateHex();
    }
    private void savePersonalColor() {
        if (!AccentPalette.validHex(hexDraft) || AccentPalette.builtIn(rgb)) return;
        var prefs = ToastPreferences.get(directory);
        var colors = new ArrayList<>(prefs.savedColors());
        if (colors.contains(rgb) || colors.size() >= AccentPalette.MAX_SAVED_COLORS) return;
        colors.add(rgb);
        ToastPreferences.set(directory, prefs.withSavedColors(colors));
        savedPage = (colors.size() - 1) / savedButtons.length;
        refreshSavedColors();
    }

    private void deletePersonalColor() {
        if (!AccentPalette.validHex(hexDraft) || AccentPalette.builtIn(rgb)) return;
        var prefs = ToastPreferences.get(directory);
        var colors = new ArrayList<>(prefs.savedColors());
        if (!colors.remove(Integer.valueOf(rgb))) return;
        ToastPreferences.set(directory, prefs.withSavedColors(colors));
        // Removing a favorite does not change the color being edited or applied.
        refreshSavedColors();
    }

    private void refreshSavedColors() {
        if (savedButtons == null || saveColor == null || deleteColor == null) return;
        var colors = ToastPreferences.get(directory).savedColors();
        int maxPage = Math.max(0, (colors.size() - 1) / savedButtons.length);
        savedPage = Math.clamp(savedPage, 0, maxPage);
        previousPage.active = savedPage > 0;
        nextPage.active = savedPage < maxPage;
        for (int i = 0; i < savedButtons.length; i++) {
            int index = savedPage * savedButtons.length + i;
            savedButtons[i].setColor(index < colors.size() ? colors.get(index) : null);
        }
        boolean valid = AccentPalette.validHex(hexDraft);
        saveColor.active = valid && !AccentPalette.builtIn(rgb) && !colors.contains(rgb)
                && colors.size() < AccentPalette.MAX_SAVED_COLORS;
        deleteColor.active = valid && !AccentPalette.builtIn(rgb) && colors.contains(rgb);
    }

    @Override public void onClose() {
        if (parent instanceof MusicToastOptionsScreen options) options.refreshColorLabel();
        if (minecraft != null) minecraft.gui.setScreen(parent);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
        super.extractRenderState(g, mouseX, mouseY, delta);
        int hueY = hueSlider.getY() + hueSlider.getHeight();
        for (int i = 0; i < 24; i++) {
            int x1 = left + hueSlider.getWidth() * i / 24, x2 = left + hueSlider.getWidth() * (i + 1) / 24;
            g.fill(x1, hueY, x2, hueY + 2, 0xFF000000 | AccentPalette.hsv(i / 24.0f, 1, 1));
        }
        int x = left, y = previewY;
        // Keep the edit box on the foreground: the swatch and progress do not overlap it.
        drawSwatch(g, x + 3, y + 3, rgb);
        int start = hexField.getX() + hexField.getWidth() + 8;
        int end = left + panelWidth - 3;
        if (end > start + 8) {
            int point = start + (end - start) / 2;
            g.fill(start - 1, y + 9, end + 1, y + 16, 0xFF181C18);
            g.fill(start, y + 10, end, y + 15, 0xFF505850);
            g.fill(start, y + 10, point, y + 15, 0xFF000000 | rgb);
            g.fill(start, y + 10, point, y + 11, AccentPalette.shade(rgb, 0xFFD1EDBA));
            g.fill(start, y + 14, point, y + 15, AccentPalette.shade(rgb, 0xFF6D9C62));
        }
    }

    /** 17x17 bevel: stepped corners, separate edge lights, and subtle asymmetric pixel detail. */
    private static void drawSwatch(GuiGraphicsExtractor g, int x, int y, int color) {
        int base = 0xFF000000 | color;
        int rim = AccentPalette.shade(color, 0xFF55794F);
        int shadow = AccentPalette.shade(color, 0xFF79A76A);
        int mid = AccentPalette.shade(color, 0xFF92C07D);
        int light = AccentPalette.shade(color, 0xFFD1EDBA);
        int shine = AccentPalette.shade(color, 0xFFE1F3C9);
        int soft = AccentPalette.shade(color, 0xFFB4DB9C);
        g.fill(x+1,y,x+16,y+17,rim);
        g.fill(x,y+1,x+17,y+16,rim);
        g.fill(x+2,y+2,x+15,y+15,base);
        g.fill(x+2,y+1,x+15,y+2,light);
        g.fill(x+1,y+2,x+2,y+14,light);
        g.fill(x+3,y+2,x+10,y+3,shine);
        g.fill(x+2,y+3,x+3,y+8,shine);
        g.fill(x+10,y+2,x+14,y+3,soft);
        g.fill(x+2,y+8,x+3,y+13,soft);
        g.fill(x+15,y+2,x+16,y+15,shadow);
        g.fill(x+2,y+15,x+15,y+16,shadow);
        g.fill(x+14,y+5,x+15,y+14,mid);
        g.fill(x+5,y+14,x+15,y+15,mid);
        g.fill(x+12,y+15,x+15,y+16,rim);
        g.fill(x+3,y+4,x+6,y+5,soft);
        g.fill(x+3,y+5,x+4,y+7,soft);
        g.fill(x+11,y+12,x+14,y+13,mid);
        g.fill(x+13,y+10,x+14,y+12,mid);
    }

    // The pixel-art tile itself is the button. A tiny underline indicates
    // selection/focus without a separate gray backing or rectangular border.
    private static void drawPaletteColor(GuiGraphicsExtractor g, int x, int y, int w, int h,
            int color, boolean selected, boolean highlighted) {
        int side = Math.min(SWATCH_SIZE, w);
        int sx = x + (w - side) / 2, sy = y + (h - SWATCH_SIZE) / 2;
        if (side == SWATCH_SIZE) drawSwatch(g, sx, sy, color);
        else g.fill(sx, sy + (SWATCH_SIZE - side) / 2, sx + side,
                sy + (SWATCH_SIZE - side) / 2 + side, 0xFF000000 | color);
        if (selected || highlighted) g.fill(sx, y + h - 1, sx + side, y + h,
                selected ? 0xFFFFFFFF : 0xFFB0B0B0);
    }

    private final class PresetButton extends AbstractButton {
        private final int color;
        PresetButton(int x, int y, int w, int h, int color, String name) {
            super(x,y,w,h,Component.translatable("options.musictoastenhanced.color.preset." + name));
            this.color = color;
            setTooltip(Tooltip.create(getMessage().copy().append(" " + AccentPalette.hex(color))));
        }
        @Override public void onPress(InputWithModifiers input) { setRgb(color); }
        @Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            drawPaletteColor(g, x, y, w, h, color, color == rgb, isHovered || isFocused());
        }
    }

    private final class SavedColorButton extends AbstractButton {
        private Integer color;
        SavedColorButton(int x, int y) {
            super(x, y, SAVED_BUTTON_WIDTH, 20, Component.empty());
            setColor(null);
        }
        void setColor(Integer next) {
            color = next;
            active = next != null;
            setMessage(next == null ? Component.empty() : Component.literal(AccentPalette.hex(next)));
            setTooltip(next == null ? null : Tooltip.create(Component.translatable(
                    "options.musictoastenhanced.color.saved", AccentPalette.hex(next))));
        }
        @Override public void onPress(InputWithModifiers input) { if (color != null) setRgb(color); }
        @Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY();
            if (color != null) drawPaletteColor(g, x, y, getWidth(), getHeight(), color,
                    color == rgb, isHovered || isFocused());
        }
    }

    private final class ColorSlider extends AbstractSliderButton {
        private final int channel;
        ColorSlider(int x, int y, int w, int h, int channel) {
            super(x, y, w, h, Component.empty(), channel < 0 ? hue : AccentPalette.channel(rgb, channel) / 255.0);
            this.channel = channel;
            updateMessage();
        }
        void syncValue() {
            value = channel < 0 ? hue : AccentPalette.channel(rgb, channel) / 255.0;
            updateMessage();
        }
        @Override protected void updateMessage() {
            String name = channel < 0 ? "hue" : new String[]{"red","green","blue"}[channel];
            setMessage(Component.translatable("options.musictoastenhanced.color." + name,
                    channel < 0 ? (int)Math.round(value * 360) : (int)Math.round(value * 255)));
        }
        @Override protected void applyValue() {
            if (channel < 0) setHsv((float)value, saturation, brightness);
            else setRgb(AccentPalette.withChannel(rgb, channel, (int)Math.round(value * 255)));
        }
    }

    private final class ColorPlane extends AbstractWidget {
        ColorPlane(int x, int y, int w, int h) {
            super(x, y, w, h, Component.translatable("options.musictoastenhanced.color.sv"));
        }
        private void select(double x, double y) {
            setHsv(hue, (float)Math.clamp((x - getX()) / Math.max(1, getWidth() - 1), 0.0, 1.0),
                    1 - (float)Math.clamp((y - getY()) / Math.max(1, getHeight() - 1), 0.0, 1.0));
        }
        @Override public void onClick(MouseButtonEvent event, boolean doubleClick) { select(event.x(), event.y()); }
        @Override protected void onDrag(MouseButtonEvent event, double dx, double dy) { select(event.x(), event.y()); }
        @Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
        @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            // Column gradients avoid hundreds of separate tiny rectangles.
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int strips = Math.min(32, w);
            for (int i = 0; i < strips; i++) {
                int x1 = x + w * i / strips, x2 = x + w * (i + 1) / strips;
                int color = AccentPalette.hsv(hue, i / (float)Math.max(1, strips - 1), 1);
                g.fillGradient(x1, y, x2, y + h, 0xFF000000 | color, 0xFF000000);
            }
            int cx = Math.clamp(x + Math.round(saturation * (w - 1)), x + 2, x + w - 3);
            int cy = Math.clamp(y + Math.round((1 - brightness) * (h - 1)), y + 2, y + h - 3);
            g.outline(cx - 2, cy - 2, 5, 5, 0xFF000000);
            g.outline(cx - 1, cy - 1, 3, 3, 0xFFFFFFFF);
        }
    }
}
