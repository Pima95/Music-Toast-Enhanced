// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import java.util.Locale;
import java.awt.Color;

/** Rebase the existing green pixel-art palette; default reproduces every original color. */
public final class AccentPalette {
    public static final int DEFAULT = 0xA9DB96;
    public static final java.util.List<Integer> PRESETS = java.util.List.of(
            0xD96565, 0xE8A15B, 0xE7CD69, 0x60C7C4, 0x729BEB, 0xAD83DF, 0xDD80B5);
    public static final int MAX_SAVED_COLORS = 64;
    private AccentPalette() {}

    public static boolean builtIn(int color) {
        return color == DEFAULT || PRESETS.contains(color);
    }

    /** Normalize untrusted config entries while retaining insertion order. */
    public static java.util.List<Integer> personalColors(java.util.List<Integer> colors) {
        var unique = new java.util.LinkedHashSet<Integer>();
        for (Integer color : colors) {
            if (color == null || color < 0 || color > 0xFFFFFF || builtIn(color)) continue;
            unique.add(color);
            if (unique.size() >= MAX_SAVED_COLORS) break;
        }
        return java.util.List.copyOf(unique);
    }

    public static java.util.List<Integer> parsePersonalColors(String value) {
        if (value == null || value.isBlank()) return java.util.List.of();
        var result = new java.util.ArrayList<Integer>();
        for (String token : value.split(",")) {
            token = token.trim();
            if (validHex(token)) result.add(parse(token));
        }
        return personalColors(result);
    }

    public static String serializePersonalColors(java.util.List<Integer> colors) {
        return personalColors(colors).stream().map(AccentPalette::hex).collect(java.util.stream.Collectors.joining(","));
    }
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
