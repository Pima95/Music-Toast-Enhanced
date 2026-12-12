// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import java.util.Locale;
import java.awt.Color;

/** Rebase the existing green pixel-art palette; default reproduces every original color. */
public final class AccentPalette {
    public static final int DEFAULT = 0xA9DB96;
    private AccentPalette() {}
    public static String hex(int rgb) { return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF); }
    public static boolean validHex(String value) {
        return value != null && value.matches("#?[0-9a-fA-F]{6}");
    }
    public static int parse(String value) {
        if (!validHex(value)) return DEFAULT;
        return Integer.parseInt(value.replace("#", ""), 16);
    }
    public static int channel(int rgb, int index) { return (rgb >> (16 - 8 * index)) & 255; }
    public static int withChannel(int rgb, int index, int value) {
        int shift = 16 - 8 * index;
        return (rgb & ~(255 << shift)) | (Math.clamp(value, 0, 255) << shift);
    }
    public static int shade(int accent, int original) {
        if ((accent & 0xFFFFFF) == DEFAULT) return original;
        // Transfer brightness detail by mixing with black/white; preserve the chosen hue.
        int source = original & 0xFFFFFF;
        int originalLight = 54 * channel(source, 0) + 183 * channel(source, 1) + 19 * channel(source, 2);
        int baseLight = 54 * channel(DEFAULT, 0) + 183 * channel(DEFAULT, 1) + 19 * channel(DEFAULT, 2);
        double t = originalLight >= baseLight
                ? (originalLight - baseLight) / (65280.0 - baseLight)
                : (baseLight - originalLight) / (double)baseLight;
        int target = originalLight >= baseLight ? 255 : 0;
        int out = 0;
        for (int i = 0; i < 3; i++) {
            int v = channel(accent, i);
            out = (out << 8) | (int)Math.round(v + (target - v) * t);
        }
        return (original & 0xFF000000) | out;
    }
    public static int hsv(float hue, float saturation, float brightness) {
        return Color.HSBtoRGB(hue, saturation, brightness) & 0xFFFFFF;
    }
    public static float[] hsv(int rgb) {
        return Color.RGBtoHSB(channel(rgb, 0), channel(rgb, 1), channel(rgb, 2), null);
    }
}
