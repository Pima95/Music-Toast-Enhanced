// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.gui;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.util.Properties;
import java.util.Locale;
import java.util.List;
import java.util.ArrayList;
import io.github.pima95.musictoastenhanced.music.LocalTrackLibrary;
import io.github.pima95.musictoastenhanced.MusicToastEnhanced;

/** Client-only preferences, independent of vanilla visibility. */
public final class ToastPreferences {
    public enum Corner {
        TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT;
        public boolean right() { return this == TOP_RIGHT || this == BOTTOM_RIGHT; }
        public boolean bottom() { return this == BOTTOM_LEFT || this == BOTTOM_RIGHT; }
        public Corner next() { return values()[(ordinal() + 1) % values().length]; }
    }
    public enum Size {
        LARGE(176, 62), MEDIUM(150, 46), SMALL(120, 30);
        private final int width, height;
        Size(int width, int height) { this.width = width; this.height = height; }
        public int width() { return width; }
        public int height() { return height; }
        public Size next() { return values()[(ordinal() + 1) % values().length]; }
    }
    public record Values(Corner corner, Size size, boolean inventory, int accent,
            List<Integer> savedColors, boolean minecraftPackEnabled, List<String> musicPackOrder, boolean shuffle,
            boolean titleToast, boolean gameplayToast) {
        public Values {
            savedColors = AccentPalette.personalColors(savedColors);
            var order = new ArrayList<>(LocalTrackLibrary.normalizeSelection(musicPackOrder));
            if (minecraftPackEnabled && !order.contains(LocalTrackLibrary.MINECRAFT))
                order.addFirst(LocalTrackLibrary.MINECRAFT);
            else if (!minecraftPackEnabled) order.remove(LocalTrackLibrary.MINECRAFT);
            musicPackOrder = List.copyOf(order);
        }
        public Values(Corner corner, Size size, boolean inventory, int accent,
                List<Integer> savedColors, boolean minecraftPackEnabled, List<String> musicPackOrder, boolean shuffle) {
            this(corner, size, inventory, accent, savedColors, minecraftPackEnabled, musicPackOrder, shuffle, true, false);
        }
        public Values(Corner corner, Size size, boolean inventory, int accent,
                List<Integer> savedColors, boolean minecraftPackEnabled, List<String> musicPackOrder) {
            this(corner, size, inventory, accent, savedColors, minecraftPackEnabled, musicPackOrder, true);
        }
        public Values(Corner corner, Size size, boolean inventory, int accent,
                List<Integer> savedColors, boolean minecraftPackEnabled) {
            this(corner, size, inventory, accent, savedColors, minecraftPackEnabled, List.of());
        }
        public Values(Corner corner, Size size) { this(corner, size, false, AccentPalette.DEFAULT); }
        public Values(Corner corner, Size size, boolean inventory, int accent) {
            this(corner, size, inventory, accent, List.of(), true);
        }
        public Values withCorner(Corner next) { return new Values(next, size, inventory, accent, savedColors, minecraftPackEnabled, musicPackOrder, shuffle, titleToast, gameplayToast); }
        public Values withSize(Size next) { return new Values(corner, next, inventory, accent, savedColors, minecraftPackEnabled, musicPackOrder, shuffle, titleToast, gameplayToast); }
        public Values withInventory(boolean next) { return new Values(corner, size, next, accent, savedColors, minecraftPackEnabled, musicPackOrder, shuffle, titleToast, gameplayToast); }
        public Values withAccent(int next) { return new Values(corner, size, inventory, next & 0xFFFFFF, savedColors, minecraftPackEnabled, musicPackOrder, shuffle, titleToast, gameplayToast); }
        public Values withSavedColors(List<Integer> next) { return new Values(corner, size, inventory, accent, next, minecraftPackEnabled, musicPackOrder, shuffle, titleToast, gameplayToast); }
        public Values withMinecraftPackEnabled(boolean next) { return new Values(corner, size, inventory, accent, savedColors, next, musicPackOrder, shuffle, titleToast, gameplayToast); }
        public Values withShuffle(boolean next) {
            return new Values(corner, size, inventory, accent, savedColors, minecraftPackEnabled, musicPackOrder, next, titleToast, gameplayToast);
        }
        public Values withTitleToast(boolean next) {
            return new Values(corner, size, inventory, accent, savedColors, minecraftPackEnabled, musicPackOrder, shuffle, next, gameplayToast);
        }
        public Values withGameplayToast(boolean next) {
            return new Values(corner, size, inventory, accent, savedColors, minecraftPackEnabled, musicPackOrder, shuffle, titleToast, next);
        }
        public Values withMusicPacks(List<String> order) {
            var normalized = LocalTrackLibrary.normalizeSelection(order);
            return new Values(corner, size, inventory, accent, savedColors,
                    normalized.contains(LocalTrackLibrary.MINECRAFT), normalized, shuffle, titleToast, gameplayToast);
        }
    }
    public static final Values DEFAULTS = new Values(Corner.TOP_LEFT, Size.LARGE);
    private static Path loadedPath;
    private static Values values = DEFAULTS;
    private ToastPreferences() {}

    public static Values parse(Properties p) {
        return new Values(parseEnum(Corner.class, p.getProperty("position"), DEFAULTS.corner()),
                parseEnum(Size.class, p.getProperty("size"), DEFAULTS.size()),
                Boolean.parseBoolean(p.getProperty("inventory", "false")),
                AccentPalette.parse(p.getProperty("accent")),
                AccentPalette.parsePersonalColors(p.getProperty("savedColors")),
                !"false".equalsIgnoreCase(p.getProperty("minecraftPackEnabled", "true").trim()),
                LocalTrackLibrary.parseSelection(p.getProperty("musicPackOrder")),
                !"false".equalsIgnoreCase(p.getProperty("shuffle", "true").trim()),
                Boolean.parseBoolean(p.getProperty("titleToast", "true")),
                Boolean.parseBoolean(p.getProperty("gameplayToast", "false")));
    }
    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value, E fallback) {
        if (value == null) return fallback;
        try { return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException e) { return fallback; }
    }
    public static Properties serialize(Values v) {
        Properties p = new Properties();
        p.setProperty("position", v.corner().name());
        p.setProperty("size", v.size().name());
        p.setProperty("inventory", Boolean.toString(v.inventory()));
        p.setProperty("accent", AccentPalette.hex(v.accent()));
        p.setProperty("savedColors", AccentPalette.serializePersonalColors(v.savedColors()));
        p.setProperty("minecraftPackEnabled", Boolean.toString(v.minecraftPackEnabled()));
        p.setProperty("musicPackOrder", LocalTrackLibrary.serializeSelection(v.musicPackOrder()));
        p.setProperty("shuffle", Boolean.toString(v.shuffle()));
        p.setProperty("titleToast", Boolean.toString(v.titleToast()));
        p.setProperty("gameplayToast", Boolean.toString(v.gameplayToast()));
        return p;
    }
    public static Values get(Path gameDirectory) {
        Path file = gameDirectory.toAbsolutePath().normalize().resolve("config").resolve("musictoastenhanced.properties");
        if (!file.equals(loadedPath)) {
            loadedPath = file;
            values = DEFAULTS;
            if (Files.exists(file)) {
                try (var in = Files.newInputStream(file)) {
                    Properties p = new Properties();
                    p.load(in);
                    values = parse(p);
                } catch (IOException | IllegalArgumentException e) {
                    MusicToastEnhanced.LOGGER.warn("Could not read Music Toast preferences; using defaults", e);
                }
            }
        }
        return values;
    }
    public static void set(Path gameDirectory, Values selected) {
        get(gameDirectory);
        values = selected;
        Path file = loadedPath;
        Path temp = null;
        try {
            Files.createDirectories(file.getParent());
            temp = Files.createTempFile(file.getParent(), "musictoastenhanced-", ".tmp");
            Properties p = new Properties();
            if (Files.exists(file)) {
                try (var in = Files.newInputStream(file)) { p.load(in); }
                catch (IllegalArgumentException ignored) { p.clear(); }
            }
            p.putAll(serialize(selected));
            try (var out = Files.newOutputStream(temp)) {
                p.store(out, "Music Toast Enhanced client preferences");
            }
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            MusicToastEnhanced.LOGGER.warn("Could not save Music Toast preferences", e);
        } finally {
            if (temp != null) try { Files.deleteIfExists(temp); } catch (IOException ignored) {}
        }
    }
}
