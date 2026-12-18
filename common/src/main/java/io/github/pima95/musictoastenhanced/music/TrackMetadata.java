// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Properties;
import java.util.regex.Pattern;

/** Optional UTF-8 pack metadata. Keys are exact relative media names, not executable paths. */
public final class TrackMetadata {
    private static final int LIMIT = 65536;
    private static final int TITLE_LIMIT = 160;
    private static final Pattern UNSAFE_TITLE = Pattern.compile("[\\p{Cc}\\p{Cf}\\p{Cs}\\p{Zl}\\p{Zp}]");
    private TrackMetadata() {}

    public static Properties read(LocalTrackLibrary.Pack pack) throws IOException {
        var result = new Properties();
        if (!pack.folder() || pack.tracks().isEmpty()) return result;
        var first = pack.tracks().getFirst();
        LocalTrackLibrary.Source metadata;
        if (pack.archive()) metadata = new LocalTrackLibrary.Source(first.path(), "tracks.properties");
        else metadata = new LocalTrackLibrary.Source(first.path().getParent().resolve("tracks.properties"), null);
        byte[] bytes;
        try (var in = metadata.open()) { bytes = in.readNBytes(LIMIT + 1); }
        catch (IOException e) { return result; } // optional metadata; audio still plays
        if (bytes.length > LIMIT) throw new IOException("tracks.properties exceeds 64 KiB");
        try (var reader = new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            result.load(reader);
        }
        return result;
    }

    public static String title(Properties properties, LocalTrackLibrary.Source source) {
        String key = source.entry() == null ? source.name() : source.entry();
        String title = clean(properties.getProperty("title." + key, ""));
        if (title.isEmpty()) {
            String name = source.name();
            int dot = name.lastIndexOf('.');
            title = clean(dot > 0 ? name.substring(0, dot) : name);
            if (title.isEmpty()) title = clean(name);
        }
        if (title.length() <= TITLE_LIMIT) return title;
        // Keep the existing UTF-16 budget without splitting a supplementary character.
        int end = Character.isHighSurrogate(title.charAt(TITLE_LIMIT - 1)) ? TITLE_LIMIT - 1 : TITLE_LIMIT;
        return title.substring(0, end).stripTrailing();
    }

    private static String clean(String title) {
        return UNSAFE_TITLE.matcher(title).replaceAll(" ").strip();
    }
}
