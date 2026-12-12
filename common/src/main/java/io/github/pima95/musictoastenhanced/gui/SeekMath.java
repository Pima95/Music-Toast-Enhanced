// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

/** Stable pixel-to-time mapping, independent of title and changing timestamps. */
public final class SeekMath {
    private SeekMath() {}

    public static double fraction(double x, int start, int end) {
        if (!Double.isFinite(x) || end <= start) return 0;
        return Math.clamp((x - start) / (end - start), 0.0, 1.0);
    }

    public static int pixel(double fraction, int start, int end) {
        return start + (int)Math.round(Math.clamp(fraction, 0.0, 1.0) * (end - start));
    }

    public static double target(double fraction, double duration) {
        if (!Double.isFinite(fraction) || !Double.isFinite(duration) || duration <= 0) return Double.NaN;
        // Leave a short playable tail instead of requesting an empty stream at EOS.
        return Math.min(Math.clamp(fraction, 0.0, 1.0) * duration, Math.max(0, duration - Math.min(0.1, duration / 2)));
    }
}
