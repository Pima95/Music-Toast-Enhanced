// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.bettermusictoast.gui;

/** Integer GUI-pixel layout, anchored to the actual vanilla background. */
public record MusicToastLayout(int x, int y, int width, int vanillaHeight, int shift) {
    public static final int EXTRA_HEIGHT = 18;
    public static final int BUTTON_SIZE = 14;
    public static final int BUTTON_GAP = 8;

    public static MusicToastLayout fit(int x, int y, int width, int height, int screenWidth, int screenHeight) {
        if (width < BUTTON_SIZE * 3 + BUTTON_GAP * 2 + 8 || height <= 0
                || x < 0 || x + width > screenWidth || y < 0 || y + height > screenHeight) return null;
        int shift = Math.min(0, screenHeight - 2 - (y + height + EXTRA_HEIGHT));
        // Vanilla's pause-menu toast is allowed to start at the very top of the GUI.
        if (y + shift < 0) return null;
        return new MusicToastLayout(x, y + shift, width, height, shift);
    }

    public int buttonX(int index) {
        return x + (width - (3 * BUTTON_SIZE + 2 * BUTTON_GAP)) / 2 + index * (BUTTON_SIZE + BUTTON_GAP);
    }

    public int buttonY() {
        return y + vanillaHeight - 1;
    }

    public int height() {
        return vanillaHeight + EXTRA_HEIGHT;
    }
}
