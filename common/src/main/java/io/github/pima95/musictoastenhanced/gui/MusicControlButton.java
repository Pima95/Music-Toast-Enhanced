// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

/** Uniform 16px buttons, 14px frames and centered 8px glyphs. */
final class MusicControlButton extends AbstractButton {
    enum Kind { PREVIOUS, PLAY_PAUSE, NEXT }
    // Fixed sprites stitched into the GUI atlas on resource reload, not per frame.
    private static final net.minecraft.resources.Identifier[][] GLYPHS = {
        {sprite("previous"), sprite("previous_disabled")},
        {sprite("play"), sprite("play_disabled")},
        {sprite("pause"), sprite("pause_disabled")},
        {sprite("next"), sprite("next_disabled")}
    };
    private static net.minecraft.resources.Identifier sprite(String name) {
        return net.minecraft.resources.Identifier.fromNamespaceAndPath("musictoastenhanced", "toast/" + name);
    }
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

    @Override public void onPress(InputWithModifiers input) {
        if (visible && active) action.run();
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }

    @Override protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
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
        int glyph = switch (kind) {
            case PREVIOUS -> 0;
            case PLAY_PAUSE -> paused ? 1 : 2;
            case NEXT -> 3;
        };
        g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,
                GLYPHS[glyph][active ? 0 : 1], x + 4, y + 4, 8, 8);
    }
}
