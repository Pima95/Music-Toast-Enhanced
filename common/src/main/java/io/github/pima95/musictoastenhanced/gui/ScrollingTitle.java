// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

/** Pixel-aligned back-and-forth marquee with a reading pause at both ends. */
public final class ScrollingTitle {
    private ScrollingTitle() {}
    public static int offset(int textWidth, int viewport, long elapsedMillis) {
        int overflow = Math.max(0, textWidth - viewport);
        if (overflow == 0) return 0;
        long travel = overflow * 50L; // 20 GUI pixels per second
        long hold = 1200;
        long t = Math.floorMod(elapsedMillis, 2 * (hold + travel));
        if (t < hold) return 0;
        t -= hold;
        if (t < travel) return (int)(t / 50);
        t -= travel;
        if (t < hold) return overflow;
        return overflow - (int)((t - hold) / 50);
    }
}
