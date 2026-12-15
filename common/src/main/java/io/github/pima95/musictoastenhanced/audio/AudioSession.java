// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/** Current-JVM generated files only. Call while holding the decoder conversion lock. */
final class AudioSession {
    private static final int MAX_FILES = 1024;
    private final Path directory;
    private final Set<Path> owned = new LinkedHashSet<>();

    AudioSession(Path root) throws IOException {
        directory = Files.createTempDirectory(root.toRealPath(), "mte-audio-session-");
    }

    Path directory() throws IOException {
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)
                || !directory.toRealPath().equals(directory))
            throw new IOException("Audio session directory changed");
        return directory;
    }

    Path create(String prefix, String suffix) throws IOException {
        directory();
        // Callers may delete successfully consumed outputs themselves.
        // Prune confirmed absent paths, never retain an unlimited deleteOnExit list.
        owned.removeIf(p -> Files.notExists(p, LinkOption.NOFOLLOW_LINKS));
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
