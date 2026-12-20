// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import net.minecraft.client.input.MouseButtonEvent;
import io.github.pima95.musictoastenhanced.music.MusicProgressTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

/** Native mouse capture for one click/drag. The seek is committed on release. */
final class MusicSeekBar extends AbstractWidget {
    private final Minecraft client;
    private MusicProgressTracker.Progress progress;
    private MusicProgressTracker.Progress dragTrack;
    private int start, end, centerY;
    private double dragFraction;
    private int accent = AccentPalette.DEFAULT;
    void setAccent(int accent) { this.accent = accent; }
    private int shade(int color) { return AccentPalette.shade(accent, color); }

    MusicSeekBar(Minecraft client) {
        super(0, 0, 1, 10, Component.translatable("tooltip.musictoastenhanced.seek"));
        this.client = client;
        setTooltip(Tooltip.create(getMessage()));
        visible = false;
    }

    void update(MusicProgressTracker.Progress value, int start, int end, int centerY) {
        if (dragTrack != null && (!isFocused() || !dragTrack.sameTrack(value))) dragTrack = null;
        progress = value;
        this.start = start;
        this.end = end;
        this.centerY = centerY;
        setX(start - 2);
        setY(centerY - 5);
        setWidth(Math.max(1, end - start + 5));
        visible = end > start;
        active = visible && value.canSeek();
        if (!active) dragTrack = null;
    }

    void cancelDrag() { dragTrack = null; }

    double displayTime(int mouseX, int mouseY) {
        if (dragTrack != null) return dragFraction * dragTrack.duration();
        if (active && isMouseOver(mouseX, mouseY)) {
            return SeekMath.fraction(mouseX, start, end) * progress.duration();
        }
        return progress.elapsed();
    }

    @Override public void onClick(MouseButtonEvent event, boolean doubleClick) {
        if (!visible || !active) return;
        dragTrack = progress;
        dragFraction = SeekMath.fraction(event.x(), start, end);
    }

    @Override protected void onDrag(MouseButtonEvent event, double dx, double dy) {
        if (dragTrack != null) dragFraction = SeekMath.fraction(event.x(), start, end);
    }

    @Override public void onRelease(MouseButtonEvent event) {
        var track = dragTrack;
        dragTrack = null;
        if (track != null && visible && active && track.sameTrack(progress)) {
            MusicProgressTracker.seek(client, track, SeekMath.fraction(event.x(), start, end));
        }
    }

    // ContainerEventHandler may briefly clear and restore focus on a repeated click.
    // Check focus on the next frame, not during that synchronous focus handoff.

    @Override public void playDownSound(SoundManager manager) {
        // No UI click sound while scrubbing music.
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        boolean hover = active && (isHovered || dragTrack != null);
        int half = hover ? 2 : 1;
        g.fill(start - 1, centerY - half - 1, end + 1, centerY + half + 2, 0xFF181C18);
        g.fill(start, centerY - half, end, centerY + half + 1, 0xFF505850);
        if (progress.canSeek()) {
            double ratio = dragTrack != null ? dragFraction : Math.clamp(progress.elapsed() / progress.duration(), 0, 1);
            int point = SeekMath.pixel(ratio, start, end);
            if (point > start) g.fill(start, centerY - half, point, centerY + half + 1, shade(0xFFA9DB96));
            if (hover) {
                if (dragTrack == null) {
                    int preview = SeekMath.pixel(SeekMath.fraction(mouseX, start, end), start, end);
                    if (preview > point) g.fill(point, centerY - half, preview, centerY + half + 1, 0xFF879185);
                }
                // Original 7x7 silhouette; one-pixel bevel, highlights and shaded face.
                // Draw horizontal runs so this detail adds very few GUI submissions.
                g.fill(point - 2, centerY - 3, point + 3, centerY + 4, shade(0xFF55794F));
                g.fill(point - 3, centerY - 2, point + 4, centerY + 3, shade(0xFF55794F));
                g.fill(point - 2, centerY - 2, point + 3, centerY + 3, shade(0xFF92C07D));
                g.fill(point - 2, centerY - 1, point + 2, centerY + 2, shade(0xFFB4DB9C));
                g.fill(point - 1, centerY - 2, point + 2, centerY - 1, shade(0xFFE1F3C9));
                g.fill(point - 2, centerY - 1, point - 1, centerY + 1, shade(0xFFD1EDBA));
                g.fill(point + 2, centerY, point + 3, centerY + 2, shade(0xFF79A76A));
                g.fill(point - 1, centerY + 2, point + 2, centerY + 3, shade(0xFF79A76A));
                g.fill(point - 1, centerY - 3, point + 2, centerY - 2, shade(0xFFA9DB96));
            }
        }
    }
}
