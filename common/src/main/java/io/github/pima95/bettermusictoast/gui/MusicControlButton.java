// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** Native focus, mouse, keyboard and narration with original integer-pixel glyphs. */
final class MusicControlButton extends AbstractButton {
    enum Kind { PREVIOUS, PLAY_PAUSE, NEXT }
    private static final String[] PREVIOUS = {
        "#.......#", "#.....###", "#...#####", "#.#######", "#...#####", "#.....###", "#.......#"
    };
    private static final String[] PAUSE = {
        "##..##", "##..##", "##..##", "##..##", "##..##", "##..##"
    };
    private static final String[] PLAY = {
        "#.....", "###...", "#####.", "######", "#####.", "###...", "#....."
    };
    private final Kind kind;
    private final Runnable action;
    private boolean paused;
    private boolean initialized;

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
        Component label = Component.translatable("tooltip.bettermusictoast." + suffix);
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
        boolean highlight = active && (isHovered || isFocused());
        if (highlight) g.fill(x + 1, y + 1, x + 13, y + 13, 0xFF3B453D);
        if (kind == Kind.PLAY_PAUSE || highlight) {
            int left = x + 2, top = y + 2;
            int edge = !active ? 0xFF59645A : highlight ? 0xFFD1EDBA : 0xFFA9DB96;
            int bottom = !active ? edge : 0xFF6D9C62;
            g.fill(left + 1, top, left + 9, top + 1, edge);
            g.fill(left, top + 1, left + 1, top + 9, edge);
            g.fill(left + 9, top + 1, left + 10, top + 9, edge);
            g.fill(left + 1, top + 9, left + 9, top + 10, bottom);
        }
        String[] glyph = switch (kind) {
            case PREVIOUS, NEXT -> PREVIOUS;
            case PLAY_PAUSE -> paused ? PLAY : PAUSE;
        };
        int w = glyph[0].length(), h = glyph.length;
        int gx = x + (14 - w) / 2, gy = y + (14 - h) / 2;
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            int source = kind == Kind.NEXT ? w - 1 - i : i;
            if (glyph[j].charAt(source) != '#') continue;
            int color = !active ? 0xFF797F79 : j == 0 ? 0xFFF5F7EF : j == h - 1 ? 0xFFA6B0A7 : 0xFFE5E9E5;
            g.fill(gx + i, gy + j, gx + i + 1, gy + j + 1, color);
        }
    }
}
