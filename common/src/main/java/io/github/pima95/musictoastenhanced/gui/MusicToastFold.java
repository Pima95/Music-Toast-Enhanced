// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

/** Screen-local fold state; geometry always stays inside the collision-free anchor. */
public final class MusicToastFold {
    private static final long DURATION = 240, PEEK_DURATION = 140;
    private static final int ARROW_MARGIN = 5, PEEK_EXTRA = 12;
    private double progress, peek;
    private long previous = -1;
    private boolean manualClosed, idleOpen, wasPlaying, targetOpen;
    public void reset() {
        progress = peek = 0; previous = -1; manualClosed = false;
        idleOpen = false; wasPlaying = false; targetOpen = false;
    }
    public void toggle() {
        if (targetOpen) { manualClosed = true; idleOpen = false; }
        else { manualClosed = false; idleOpen = !wasPlaying; }
        targetOpen = !targetOpen;
    }
    public Frame update(MusicToastLayout layout, int screenWidth, boolean playing, long now) {
        return update(layout, screenWidth, playing, now, -1, -1);
    }
    private static double ease(double value) { return value * value * (3 - 2 * value); }
    private int width(MusicToastLayout layout, int tab) {
        double base = tab + PEEK_EXTRA * ease(peek);
        return (int)Math.round(base + (layout.width() - base) * ease(progress));
    }
    private static MusicToastLayout.Bounds visibleBounds(MusicToastLayout layout, boolean right, int width) {
        return new MusicToastLayout.Bounds(right ? layout.x() + layout.width() - width : layout.x(),
                layout.y(), width, layout.height());
    }
    public Frame update(MusicToastLayout layout, int screenWidth, boolean playing, long now,
                        double mouseX, double mouseY) {
        if (playing != wasPlaying) idleOpen = false;
        wasPlaying = playing;
        targetOpen = !manualClosed && (playing || idleOpen);
        long dt = previous < 0 ? 0 : Math.max(0, Math.min(DURATION, now - previous));
        previous = now;
        boolean right = layout.x() + layout.width() / 2 >= screenWidth / 2;
        int tab = switch (layout.size()) { case SMALL -> 10; case MEDIUM -> 12; case LARGE -> 14; };
        // Hit-test only the previous visible rectangle, not invisible space.
        // Once exposed, the extra width also counts as hover, so moving to
        // the arrow does not collapse the tab under the pointer.
        boolean hovered = Frame.contains(visibleBounds(layout, right, width(layout, tab)), mouseX, mouseY);
        if (!targetOpen)
            peek = Math.max(0, Math.min(1, peek + (hovered ? 1 : -1) * dt / (double)PEEK_DURATION));
        // Preserve the revealed width when clicking open; dropping peek at
        // the beginning of the main transition would briefly move backward.
        progress = Math.max(0, Math.min(1, progress + (targetOpen ? 1 : -1) * dt / (double)DURATION));
        if (progress == 1) peek = 0;
        int visibleWidth = width(layout, tab);
        int hidden = layout.width() - visibleWidth;
        int drawX = layout.x() + (right ? hidden : -hidden);
        var visible = visibleBounds(layout, right, visibleWidth);
        int aw = layout.size() == ToastPreferences.Size.SMALL ? 12 : 10;
        int ah = layout.size() == ToastPreferences.Size.SMALL ? 16 : 10;
        boolean arrowFits = visibleWidth >= aw + 2 * ARROW_MARGIN;
        int ax = right ? visible.x() + ARROW_MARGIN
                : visible.x() + visible.width() - ARROW_MARGIN - aw;
        // The small arrow is centered at the side. Larger arrows keep their
        // upper-corner placement even while the panel is partially folded.
        int ay = layout.y() + (layout.size() == ToastPreferences.Size.SMALL
                ? (layout.height() - ah) / 2 : ARROW_MARGIN);
        return new Frame(visible, new MusicToastLayout.Bounds(ax, ay, aw, ah), drawX, right,
                progress == 1 && targetOpen, progress == 0, targetOpen ? !right : right, arrowFits);
    }
    public record Frame(MusicToastLayout.Bounds visible, MusicToastLayout.Bounds arrow,
                        int drawX, boolean right, boolean expanded, boolean collapsed, boolean pointsLeft, boolean arrowFits) {
        private static boolean contains(MusicToastLayout.Bounds b, double x, double y) {
            return x >= b.x() && x < b.x() + b.width() && y >= b.y() && y < b.y() + b.height();
        }
        public boolean hovered(double x, double y) { return contains(visible, x, y); }
        public boolean toggleAt(double x, double y) {
            return hovered(x, y) && (collapsed || (arrowFits && contains(arrow, x, y)));
        }
    }
}
