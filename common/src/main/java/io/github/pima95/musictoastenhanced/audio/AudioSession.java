// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Current-JVM generated files only. Call while holding the decoder conversion lock. */
final class AudioSession {
    private static final int MAX_FILES = 1024;
    // 1 GiB playback cache plus at most 256 MiB input and 256 MiB output.
    private static final long MAX_BYTES = 1536L * 1024 * 1024;
    private final long maxBytes;
    private final Path directory;
    private final Set<Path> owned = new LinkedHashSet<>();

    AudioSession(Path root) throws IOException { this(root, MAX_BYTES); }

    // Smaller synthetic limit for tests; production uses the fixed ceiling.
    AudioSession(Path root, long maxBytes) throws IOException {
        if (maxBytes <= 0 || maxBytes > MAX_BYTES) throw new IllegalArgumentException("Invalid audio session limit");
        this.maxBytes = maxBytes;
        directory = Files.createTempDirectory(root.toRealPath(), "mte-audio-session-");
    }

    /** Called under the conversion lock before allocating any new input/output.
     * Reserve worst-case space against all surviving owned files, not just cache entries.
     * This is admission control, not an OS filesystem quota. */
    void reserve(long bytes, Long deadline, BooleanSupplier cancelled) throws IOException {
        directory();
        if (bytes < 0 || bytes > maxBytes) throw new IOException("Audio session byte limit reached");
        long remaining = maxBytes - bytes;
        int scanned = 0;
        for (var paths = owned.iterator(); paths.hasNext();) {
            if (++scanned % 16 == 0) JavaAudioDecoder.checkRequest(deadline, cancelled);
            Path path = paths.next();
            try {
                var attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (!attributes.isRegularFile() || !path.toRealPath().equals(path))
                    throw new IOException("Unexpected temporary audio file");
                long size = attributes.size();
                if (size < 0 || size > remaining) throw new IOException("Audio session byte limit reached; restart to clear");
                remaining -= size;
            } catch (NoSuchFileException missing) {
                // Import and playback consumers can discard a finished output
                // during this scan. Only forget a confirmed absent entry.
                if (!Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) throw missing;
                paths.remove();
            }
        }
    }

    Path directory() throws IOException {
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)
                || !directory.toRealPath().equals(directory))
            throw new IOException("Audio session directory changed");
        return directory;
    }

    Path create(String prefix, String suffix) throws IOException {
        directory();
        // reserve already prunes missing files. Recheck only at the file limit.
        if (owned.size() >= MAX_FILES) owned.removeIf(p -> Files.notExists(p, LinkOption.NOFOLLOW_LINKS));
        if (owned.size() >= MAX_FILES) throw new IOException("Audio session file limit reached");
        Path path = Files.createTempFile(directory, prefix, suffix);
        owned.add(path);
        return path;
    }

    void remove(Path path) throws IOException {
        if (path == null || !owned.contains(path)) return;
        directory();
        if (!Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || !path.toRealPath().equals(path))
                throw new IOException("Unexpected temporary audio file");
            Files.delete(path);
        }
        owned.remove(path);
    }

    boolean close() {
        boolean complete = true;
        for (Path path : new ArrayList<>(owned)) {
            try { remove(path); }
            catch (IOException | RuntimeException e) { complete = false; }
        }
        try {
            directory();
            Files.delete(directory); // never recurse; preserve unknown contents
        } catch (IOException | RuntimeException e) { complete = false; }
        return complete;
    }
}
