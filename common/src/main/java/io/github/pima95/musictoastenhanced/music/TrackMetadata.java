// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Properties;

/** Optional UTF-8 pack metadata. Keys are exact relative media names, not executable paths. */
public final class TrackMetadata {
    private static final int LIMIT = 65536;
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
        String title = properties.getProperty("title." + key, "").strip();
        if (title.isBlank()) {
            title = source.name();
            int dot = title.lastIndexOf('.');
            if (dot > 0) title = title.substring(0, dot);
        }
        title = title.replaceAll("[\\p{Cntrl}\\p{Cf}]", " ").strip();
        return title.length() > 160 ? title.substring(0, 160) : title;
    }
}
