// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import java.nio.file.Path;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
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

    public ToastColorScreen(Screen parent, Path directory) {
        super(Component.translatable("options.musictoastenhanced.color.title"));
        this.parent = parent; this.directory = directory;
        rgb = ToastPreferences.get(directory).accent();
        updateHsv(false);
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
    }
    @Override protected void init() {
        panelWidth = Math.min(300, width - 16);
        left = (width - panelWidth) / 2;
        top = 24;
        int footer = height - 24;
        int rgbWidth = (panelWidth - 8) / 2;
        int planeHeight = Math.max(28, Math.min(82, footer - top - 48));
        int planeWidth = panelWidth - rgbWidth - 8;
        plane = addRenderableWidget(new ColorPlane(left, top, planeWidth, planeHeight));
        hueSlider = addRenderableWidget(new ColorSlider(left, top + planeHeight + 3, planeWidth, 20, -1));
        channels = new ColorSlider[3];
        for (int i = 0; i < 3; i++)
            channels[i] = addRenderableWidget(new ColorSlider(left + planeWidth + 8, top + i * 22, rgbWidth, 20, i));
        int resetY = Math.max(top + 66, top + planeHeight + 23) + 2;
        previewY = resetY;
        int resetWidth = rgbWidth;
        addRenderableWidget(Button.builder(Component.translatable("options.musictoastenhanced.color.reset"), b -> {
            rgb = AccentPalette.DEFAULT; updateHsv(false); sync();
        }).bounds(left + planeWidth + 8, resetY, resetWidth, 20).build());
        int buttonWidth = (panelWidth - 4) / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> {
            ToastPreferences.set(directory, ToastPreferences.get(directory).withAccent(rgb));
            onClose();
        }).bounds(left, footer, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("options.musictoastenhanced.color.cancel"), b -> onClose())
                .bounds(left + buttonWidth + 4, footer, buttonWidth, 20).build());
    }
    @Override public void onClose() {
        if (parent instanceof MusicToastOptionsScreen options) options.refreshColorLabel();
        if (minecraft != null) minecraft.setScreen(parent);
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.drawCenteredString(font, title, width / 2, 8, 0xFFFFFFFF);
        super.render(g, mouseX, mouseY, delta);
        int previewWidth = (panelWidth - 8) / 2;
        int hueY = hueSlider.getY() + hueSlider.getHeight();
        for (int i = 0; i < 24; i++) {
            int x1 = left + hueSlider.getWidth() * i / 24, x2 = left + hueSlider.getWidth() * (i + 1) / 24;
            g.fill(x1, hueY, x2, hueY + 2, 0xFF000000 | AccentPalette.hsv(i / 24.0f, 1, 1));
        }
        int x = left, y = previewY;
        if (y + 22 < height - 24) {
            g.fill(x, y, x + previewWidth, y + 22, 0xFF202420);
            g.fill(x + 4, y + 4, x + 17, y + 17, 0xFF000000 | rgb);
            g.fill(x + 5, y + 5, x + 16, y + 7, AccentPalette.shade(rgb, 0xFFE1F3C9));
            g.fill(x + 5, y + 14, x + 16, y + 16, AccentPalette.shade(rgb, 0xFF55794F));
            g.drawString(font, AccentPalette.hex(rgb), x + 22, y + 3, 0xFFFFFFFF);
            g.fill(x + 22, y + 14, x + previewWidth - 4, y + 18, 0xFF505850);
            g.fill(x + 22, y + 14, x + 22 + Math.max(0, (previewWidth - 26) / 2), y + 18, 0xFF000000 | rgb);
        } else {
            g.fill(left + 2, 19, left + 10, 23, 0xFF000000 | rgb);
            g.drawString(font, AccentPalette.hex(rgb), left + 12, 16, 0xFFFFFFFF);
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
        @Override public void onClick(double x, double y) { select(x, y); }
        @Override protected void onDrag(double x, double y, double dx, double dy) { select(x, y); }
        @Override protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
        @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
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
            g.renderOutline(cx - 2, cy - 2, 5, 5, 0xFF000000);
            g.renderOutline(cx - 1, cy - 1, 3, 3, 0xFFFFFFFF);
        }
    }
}
