// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** Uniform 16px buttons, 14px frames and centered 8px glyphs. */
final class MusicControlButton extends AbstractButton {
    enum Kind { PREVIOUS, PLAY_PAUSE, NEXT }
    private static final String[] PREVIOUS = {
        "##.....#", "##....##", "##...###", "##.#####",
        "##.#####", "##...###", "##....##", "##.....#"
    };
    private static final String[] PAUSE = {
        ".##..##.", ".##..##.", ".##..##.", ".##..##.",
        ".##..##.", ".##..##.", ".##..##.", ".##..##."
    };
    private static final String[] PLAY = {
        ".#......", ".###....", ".#####..", ".######.",
        ".######.", ".#####..", ".###....", ".#......"
    };
    private final Kind kind;
    private final Runnable action;
    private boolean paused;
    private boolean initialized;
    private int accent = AccentPalette.DEFAULT;
    void setAccent(int accent) { this.accent = accent; }
    private int shade(int color) { return AccentPalette.shade(accent, color); }

    MusicControlButton(Kind kind, Runnable action) {
        super(0, 0, MusicToastLayout.BUTTON_SIZE, MusicToastLayout.BUTTON_SIZE, Component.empty());
        this.kind = kind;
        this.action = action;
        updateState(false, false);
        visible = false;
    }

    void updateState(boolean enabled, boolean paused) {
        active = enabled;
        if (initialized && this.paused == paused) return;
        initialized = true;
        this.paused = paused;
        String suffix = switch (kind) {
            case PREVIOUS -> "previous";
            case NEXT -> "next";
            case PLAY_PAUSE -> paused ? "play" : "pause";
        };
        Component label = Component.translatable("tooltip.musictoastenhanced." + suffix);
        setMessage(label);
        setTooltip(Tooltip.create(label));
    }

    @Override public void onPress() {
        if (visible && active) action.run();
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }

    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = getX(), y = getY();
        // A mouse click leaves native keyboard focus behind. It must not pin the hover fill.
        boolean hover = active && isHovered;
        boolean keyboardFocus = active && isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard();
        boolean highlighted = hover || keyboardFocus;
        int left = x + 1, top = y + 1;
        int edge = !active ? 0xFF515851 : highlighted ? shade(0xFFD1EDBA)
                : kind == Kind.PLAY_PAUSE ? shade(0xFFA9DB96) : 0xFF626A63;
        int bottom = !active ? edge : highlighted || kind == Kind.PLAY_PAUSE ? shade(0xFF6D9C62) : 0xFF444B45;
        if (hover) g.fill(left + 1, top + 1, left + 13, top + 13, shade(0xFF3B453D));
        g.fill(left + 1, top, left + 13, top + 1, edge);
        g.fill(left, top + 1, left + 1, top + 13, edge);
        g.fill(left + 13, top + 1, left + 14, top + 13, edge);
        g.fill(left + 1, top + 13, left + 13, top + 14, bottom);
        String[] glyph = switch (kind) {
            case PREVIOUS, NEXT -> PREVIOUS;
            case PLAY_PAUSE -> paused ? PLAY : PAUSE;
        };
        // Same 8x8 canvas for each glyph, with at least two empty pixels inside the frame.
        // Merge adjacent pixels in each row; identical silhouette and colors, fewer GUI submissions.
        for (int j = 0; j < 8;) {
            int color = !active ? 0xFF797F79 : j == 0 ? 0xFFF5F7EF : j == 7 ? 0xFFA6B0A7 : 0xFFE5E9E5;
            int endRow = j + 1;
            while (endRow < 8 && glyph[j].equals(glyph[endRow])
                    && (!active || (j > 0 && endRow < 7))) endRow++;
            int i = 0;
            while (i < 8) {
                if (glyph[j].charAt(kind == Kind.NEXT ? 7 - i : i) != '#') { i++; continue; }
                int start = i++;
                while (i < 8 && glyph[j].charAt(kind == Kind.NEXT ? 7 - i : i) == '#') i++;
                g.fill(x + 4 + start, y + 4 + j, x + 4 + i, y + 4 + endRow, color);
            }
            j = endRow;
        }
    }
}
