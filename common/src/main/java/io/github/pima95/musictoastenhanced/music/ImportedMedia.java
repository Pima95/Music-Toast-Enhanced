// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.regex.Pattern;

/** Existing imports have no origin registry: recognize the exact generated
 * naming convention and require explicit confirmation before removal.
 * Never accept arbitrary paths, archives, symlinks or recursive trees. */
public final class ImportedMedia {
    private static final String TITLE = "[\\p{L}\\p{N} _.-]{1,70}";
    private static final Pattern NAME = Pattern.compile("MTE-" + TITLE + "-[0-9a-f]{8}");
    private static final Pattern MEMBER = Pattern.compile("(?:0[1-9]|1[0-6]) - " + TITLE + "\\.ogg");
    private ImportedMedia() {}

    public static boolean isImported(String id) {
        if (id == null) return false;
        if (id.startsWith("file:") && id.endsWith(".ogg"))
            return NAME.matcher(id.substring(5, id.length() - 4)).matches();
        return id.startsWith("folder:") && NAME.matcher(id.substring(7)).matches();
    }

    private static List<Path> checkedMembers(Path directory) throws IOException {
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)
                || !directory.toRealPath().equals(directory))
            throw new IOException("Not an ordinary import folder");
        List<Path> members;
        try (var stream = Files.list(directory)) { members = stream.limit(17).toList(); }
        if (members.isEmpty() || members.size() > 16) throw new IOException("Unexpected import folder contents");
        for (Path member : members) {
            if (!MEMBER.matcher(member.getFileName().toString()).matches())
                throw new IOException("Import folder contains manually added content");
            LocalTrackLibrary.verifyFile(member);
        }
        return members;
    }

    /** Delete only a confirmed import. For a folder, isolate it atomically,
     * revalidate its complete contents, and never recurse into subdirectories. */
    public static void delete(Path gameDirectory, String id) throws IOException {
        if (!isImported(id)) throw new IOException("Not an imported item");
        Path root = LocalTrackLibrary.directory(gameDirectory).toRealPath();
        boolean folder = id.startsWith("folder:");
        Path target = root.resolve(id.substring(folder ? 7 : 5)).normalize();
        if (!root.equals(target.getParent())) throw new IOException("Invalid import path");
        if (!folder) {
            LocalTrackLibrary.verifyFile(target);
            Files.delete(target);
            return;
        }

        checkedMembers(target);
        // Existing hidden staging prefix is excluded by the catalog scanner.
        Path staging = Files.createTempDirectory(root, ".mte-import-delete-");
        Path isolated = staging.resolve("playlist");
        try {
            Files.move(target, isolated, StandardCopyOption.ATOMIC_MOVE);
            try {
                for (Path member : checkedMembers(isolated)) Files.delete(member);
                Files.delete(isolated);
            } catch (IOException | RuntimeException e) {
                // Preserve any remaining contents. Never overwrite another folder.
                try { Files.move(isolated, target); }
                catch (IOException restoreFailure) { e.addSuppressed(restoreFailure); }
                throw e;
            }
        } finally {
            // If rollback failed, keep the remaining isolated data for recovery.
            if (!Files.exists(isolated, LinkOption.NOFOLLOW_LINKS)) Files.deleteIfExists(staging);
        }
    }
}
