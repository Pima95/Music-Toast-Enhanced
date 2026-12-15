// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

/** Screen-local fold state; geometry always stays inside the collision-free anchor. */
public final class MusicToastFold {
    private static final long DURATION = 240;
    private double progress;
    private long previous = -1;
    private boolean manualClosed, idleOpen, wasPlaying, targetOpen;
    public void reset() {
        progress = 0; previous = -1; manualClosed = false;
        idleOpen = false; wasPlaying = false; targetOpen = false;
    }
    public void toggle() {
        if (targetOpen) { manualClosed = true; idleOpen = false; }
        else { manualClosed = false; idleOpen = !wasPlaying; }
        targetOpen = !targetOpen;
    }
    public Frame update(MusicToastLayout layout, int screenWidth, boolean playing, long now) {
        if (playing != wasPlaying) idleOpen = false;
        wasPlaying = playing;
        targetOpen = !manualClosed && (playing || idleOpen);
        long dt = previous < 0 ? 0 : Math.max(0, Math.min(DURATION, now - previous));
        previous = now;
        progress = Math.max(0, Math.min(1, progress + (targetOpen ? 1 : -1) * dt / (double)DURATION));
        double ease = progress * progress * (3 - 2 * progress);
        boolean right = layout.x() + layout.width() / 2 >= screenWidth / 2;
        int tab = switch (layout.size()) { case SMALL -> 10; case MEDIUM -> 12; case LARGE -> 14; };
        int visibleWidth = tab + (int)Math.round((layout.width() - tab) * ease);
        int hidden = layout.width() - visibleWidth;
        int drawX = layout.x() + (right ? hidden : -hidden);
        var visible = new MusicToastLayout.Bounds(right ? layout.x() + hidden : layout.x(), layout.y(),
                visibleWidth, layout.height());
        int aw = Math.min(visibleWidth, layout.size() == ToastPreferences.Size.SMALL ? 14 : 12);
        int ah = Math.min(layout.height(), layout.size() == ToastPreferences.Size.SMALL ? 18 : 12);
        int ax = right ? visible.x() : visible.x() + visible.width() - aw;
        int ay = layout.y() + (layout.size() == ToastPreferences.Size.SMALL || progress == 0
                ? (layout.height() - ah) / 2 : 1);
        return new Frame(visible, new MusicToastLayout.Bounds(ax, ay, aw, ah), drawX, right,
                progress == 1 && targetOpen, progress == 0, targetOpen ? !right : right);
    }
    public record Frame(MusicToastLayout.Bounds visible, MusicToastLayout.Bounds arrow,
                        int drawX, boolean right, boolean expanded, boolean collapsed, boolean pointsLeft) {
        private static boolean contains(MusicToastLayout.Bounds b, double x, double y) {
            return x >= b.x() && x < b.x() + b.width() && y >= b.y() && y < b.y() + b.height();
        }
        public boolean hovered(double x, double y) { return contains(visible, x, y); }
        public boolean toggleAt(double x, double y) {
            return hovered(x, y) && (collapsed || contains(arrow, x, y));
        }
    }
}
