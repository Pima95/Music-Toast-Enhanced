// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/** Own only files actually created by this import. Never recursively sweep a directory. */
final class ImportStage implements AutoCloseable {
    final Path directory;
    final Path result;
    private final Set<Path> created = new LinkedHashSet<>();

    ImportStage(Path root) throws IOException {
        directory = Files.createTempDirectory(root, ".mte-import-");
        result = directory.resolve("result");
        try { Files.createDirectory(result); }
        catch (IOException | RuntimeException e) {
            try { Files.deleteIfExists(directory); }
            catch (IOException | RuntimeException cleanup) { e.addSuppressed(cleanup); }
            throw e;
        }
    }

    private static void ordinaryDirectory(Path path) throws IOException {
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || !path.toRealPath().equals(path))
            throw new IOException("Import staging directory changed");
    }

    private void checkParent(Path path) throws IOException {
        ordinaryDirectory(directory);
        if (result.equals(path.getParent())) ordinaryDirectory(result);
        else if (!directory.equals(path.getParent())) throw new IOException("Unexpected staging path");
    }

    OutputStream create(Path path) throws IOException {
        checkParent(path);
        OutputStream out = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
        created.add(path);
        return out;
    }

    void remove(Path path) throws IOException {
        if (!created.contains(path)) return;
        // A successfully published group has moved the entire result directory.
        if (result.equals(path.getParent()) && Files.notExists(result, LinkOption.NOFOLLOW_LINKS)) {
            created.remove(path);
            return;
        }
        checkParent(path);
        if (!Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || !path.toRealPath().equals(path))
                throw new IOException("Unexpected staging file");
            Files.delete(path);
        }
        created.remove(path);
    }

    @Override public void close() {
        boolean incomplete = false;
        for (Path path : new ArrayList<>(created)) {
            try { remove(path); }
            catch (IOException | RuntimeException e) { incomplete = true; }
        }
        try {
            ordinaryDirectory(directory);
            if (!Files.notExists(result, LinkOption.NOFOLLOW_LINKS)) {
                ordinaryDirectory(result);
                Files.delete(result); // only if empty
            }
            Files.delete(directory); // only if empty
        } catch (IOException | RuntimeException e) { incomplete = true; }
        // Never report a completed publication as failed just because cleanup failed.
        // Leave unexpected content for explicit review, never delete unknown entries.
        if (incomplete) System.getLogger("musictoastenhanced").log(System.Logger.Level.WARNING,
                "Import staging cleanup incomplete; residual files preserved");
    }
}
