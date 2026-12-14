// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

/** Reversible vanilla-style horizontal slide, driven by a monotonic clock. */
public final class CompactToastAnimation {
    private double portion;
    private long previous = -1;
    public void reset() { portion = 0; previous = -1; }
    public double update(boolean playing, long nowMillis) {
        long elapsed = previous < 0 ? 0 : Math.max(0, Math.min(600, nowMillis - previous));
        previous = nowMillis;
        portion = Math.max(0, Math.min(1, portion + (playing ? 1 : -1) * elapsed / 600.0));
        return portion * portion;
    }
}
