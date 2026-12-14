// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import java.util.List;
import java.util.LinkedHashSet;

/** Integer GUI-pixel layout, anchored to the actual vanilla background. */
public record MusicToastLayout(int x, int y, int width, int vanillaHeight, int shift, ToastPreferences.Size size) {
    public MusicToastLayout(int x, int y, int width, int vanillaHeight, int shift) {
        this(x, y, width, vanillaHeight, shift, ToastPreferences.Size.LARGE);
    }
    public static final int FIXED_WIDTH = 176;
    public static final int HEADER_HEIGHT = 30;
    public static final int PROGRESS_HEIGHT = 12;
    public static final int EXTRA_HEIGHT = 32;
    public static final int BUTTON_SIZE = 16;
    public static final int BUTTON_GAP = 8;

    public static MusicToastLayout fit(int x, int y, int width, int height, int screenWidth, int screenHeight) {
        if (width < BUTTON_SIZE * 3 + BUTTON_GAP * 2 + 8 || height <= 0
                || x < 0 || x + width > screenWidth || y < 0 || y + height > screenHeight) return null;
        int shift = Math.min(0, screenHeight - 2 - (y + height + EXTRA_HEIGHT));
        // Vanilla's pause-menu toast is allowed to start at the very top of the GUI.
        if (y + shift < 0) return null;
        return new MusicToastLayout(x, y + shift, width, height, shift);
    }

    /** Preferred absolute anchor, independent of title or hover state. */
    public static MusicToastLayout atCorner(ToastPreferences.Values prefs, int screenWidth, int screenHeight) {
        var size = prefs.size();
        if (screenWidth < size.width() || screenHeight < size.height()) return null;
        int x = prefs.corner().right() ? screenWidth - size.width() : 0;
        int y = prefs.corner().bottom() ? screenHeight - size.height() : 0;
        return new MusicToastLayout(x, y, size.width(), HEADER_HEIGHT, 0, size);
    }
    /** Prefer the selected corner, then relocate; never enlarge or persist an effective size. */
    public static MusicToastLayout adaptive(ToastPreferences.Values prefs, List<Bounds> occupied,
            int screenWidth, int screenHeight) {
        for (int pass = 0; pass < 2; pass++) {
            for (int i = prefs.size().ordinal(); i < ToastPreferences.Size.values().length; i++) {
                var layout = atCorner(prefs.withSize(ToastPreferences.Size.values()[i]), screenWidth, screenHeight);
                if (layout == null) continue;
                if (pass == 0) {
                    var panel = new Bounds(layout.x(), layout.y(), layout.width(), layout.height());
                    if (occupied.stream().noneMatch(panel::overlaps)) return layout;
                } else {
                    var free = layout.avoid(occupied, screenWidth, screenHeight);
                    if (free != null) return free;
                }
            }
        }
        return null;
    }
    /** Inventory safety: reserve a real two-pixel gutter around every occupied region.
     * Returning null means hide the entire overlay, never draw a vanilla-sized fallback.
     */
    public static MusicToastLayout inventoryPlacement(ToastPreferences.Values prefs, List<Bounds> occupied,
            int screenWidth, int screenHeight) {
        if (screenWidth < ToastPreferences.Size.SMALL.width()
                || screenHeight < ToastPreferences.Size.SMALL.height()) return null;
        var protectedBounds = occupied.stream().filter(b -> b.width() > 0 && b.height() > 0)
                .map(b -> new Bounds(b.x() - 2, b.y() - 2, b.width() + 4, b.height() + 4)).toList();
        return adaptive(prefs, protectedBounds, screenWidth, screenHeight);
    }

    /** Compact title panel is fixed; gameplay top-right sits immediately below effects.
     * Reserve enough space for the normal five native slots before using that stack. */
    public static MusicToastLayout compactPlacement(ToastPreferences.Values prefs, boolean title,
            int effectsBottom, List<Bounds> occupied, int w, int h) {
        var small = prefs.withSize(ToastPreferences.Size.SMALL);
        if (title) return atCorner(small.withCorner(ToastPreferences.Corner.TOP_LEFT), w, h);
        if (small.corner() == ToastPreferences.Corner.TOP_RIGHT) {
            var anchor = atCorner(small, w, h);
            if (anchor == null || effectsBottom + anchor.height() + 160 > h) return null;
            var panel = new Bounds(anchor.x(), effectsBottom, anchor.width(), anchor.height());
            if (occupied.stream().anyMatch(panel::overlaps)) return null;
            return new MusicToastLayout(anchor.x(), effectsBottom, anchor.width(), HEADER_HEIGHT, 0, small.size());
        }
        return inventoryPlacement(small, occupied, w, h);
    }

    /** Native stack begins at the exact bottom of a visible compact panel, not a rounded slot. */
    public static int compactStackOffset(Bounds visible, int screenWidth, int nativeWidth, boolean stacked) {
        if (!stacked || visible == null || visible.x() + visible.width() <= screenWidth - nativeWidth) return 0;
        return visible.y() + visible.height();
    }

    public boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height();
    }
    public boolean showsProgress() { return size == ToastPreferences.Size.LARGE; }
    public boolean showsButtons(double mouseX, double mouseY) {
        return size != ToastPreferences.Size.SMALL || contains(mouseX, mouseY);
    }

    /** Title and note share the same visibility rule, including compact hover mode. */
    public boolean showsHeader(double mouseX, double mouseY) {
        return size != ToastPreferences.Size.SMALL || !showsButtons(mouseX, mouseY);
    }
    public int noteX() { return 7; }
    public int noteY() { return size == ToastPreferences.Size.MEDIUM ? 6 : 7; }
    public int titleX() { return 30; }
    public int titleY() { return size == ToastPreferences.Size.MEDIUM ? 10 : 11; }
    public int titleWidth() { return width - titleX() - 7; }

    /** Exclusive right/bottom coordinates; only visible occupied pixels belong here. */
    public record Bounds(int x, int y, int width, int height) {
        public boolean overlaps(Bounds other) {
            return width > 0 && height > 0 && other.width > 0 && other.height > 0
                    && x < other.x + other.width && x + width > other.x
                    && y < other.y + other.height && y + height > other.y;
        }

        /** Native pause title is a full-width StringWidget with centered text. */
        public static Bounds centeredTitle(int x, int y, int width, int height, int textWidth) {
            int visible = Math.min(width, Math.max(0, textWidth));
            int left = x + Math.round((width - visible) * 0.5F);
            // One extra pixel on the right/bottom for the native text shadow.
            return new Bounds(left, y + (height - 9) / 2, visible == 0 ? 0 : visible + 1, 10);
        }
    }

    /** Preserve the vanilla anchor when possible, otherwise find the nearest free slot.
     * Try only rectangle boundaries: a free axis-aligned slot can be moved toward
     * the original anchor until it reaches a screen or obstacle boundary.
     */
    public MusicToastLayout avoid(List<Bounds> occupied, int screenWidth, int screenHeight) {
        int maxX = screenWidth - width;
        int maxY = screenHeight - height();
        if (maxX < 0 || maxY < 0) return null;
        var xs = new LinkedHashSet<Integer>();
        var ys = new LinkedHashSet<Integer>();
        xs.add(x); xs.add(0); xs.add(maxX);
        ys.add(y); ys.add(0); ys.add(maxY);
        for (Bounds b : occupied) {
            if (b.width() <= 0 || b.height() <= 0) continue;
            xs.add(b.x() - width - 2);
            xs.add(b.x() + b.width() + 2);
            ys.add(b.y() - height() - 2);
            ys.add(b.y() + b.height() + 2);
            // Exact touching is also safe if a two-pixel gap does not fit.
            xs.add(b.x() - width);
            xs.add(b.x() + b.width());
            ys.add(b.y() - height());
            ys.add(b.y() + b.height());
        }
        MusicToastLayout best = null;
        long bestCost = Long.MAX_VALUE;
        // A bottom corner should stay on its edge whenever a safe slot exists there.
        boolean bottomAnchor = y == maxY;
        for (int cx : xs) for (int cy : ys) {
            if (cx < 0 || cy < 0 || cx > maxX || cy > maxY) continue;
            Bounds panel = new Bounds(cx, cy, width, height());
            if (occupied.stream().anyMatch(panel::overlaps)) continue;
            long cost = Math.abs((long) cx - x) + Math.abs((long) cy - y);
            if (bottomAnchor && cy != maxY) cost += (long) screenWidth + screenHeight + 1;
            if (cost < bestCost) {
                bestCost = cost;
                best = new MusicToastLayout(cx, cy, width, vanillaHeight, shift + cy - y, size);
                if (cost == 0) return best;
            }
        }
        return best;
    }

    public int buttonX(int index) {
        return x + (width - (3 * BUTTON_SIZE + 2 * BUTTON_GAP)) / 2 + index * (BUTTON_SIZE + BUTTON_GAP);
    }

    public int buttonY() {
        return y + switch (size) {
            case LARGE -> vanillaHeight + PROGRESS_HEIGHT;
            case MEDIUM -> 26;
            case SMALL -> (height() - BUTTON_SIZE) / 2;
        };
    }

    public int height() {
        return size == ToastPreferences.Size.LARGE ? vanillaHeight + EXTRA_HEIGHT : size.height();
    }
}
