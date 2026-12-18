// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.regex.Pattern;

/** Only registered, unchanged imports may be deleted. Names alone are
 * retained for identifying legacy imports visually, never as deletion authority. */
public final class ImportedMedia {
    private static final String TITLE = "[\\p{L}\\p{N} _.-]{1,70}";
    private static final Pattern NAME = Pattern.compile("MTE-" + TITLE + "-[0-9a-f]{8}");
    private static final Pattern MEMBER = Pattern.compile("(?:0[1-9]|1[0-6]) - " + TITLE + "\\.(?:ogg|wav)");
    private ImportedMedia() {}

    public static boolean isImported(String id) {
        if (id == null) return false;
        if (id.startsWith("file:") && (id.endsWith(".ogg") || id.endsWith(".wav")))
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

    private static Path record(Path root, String id, boolean create) throws IOException {
        if (!isImported(id)) throw new IOException("Not an imported item");
        Path registry = root.resolve(".mte-import-registry");
        if (create && !Files.exists(registry, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(registry);
        if (!Files.isDirectory(registry, LinkOption.NOFOLLOW_LINKS)
                || !registry.toRealPath().equals(registry)) throw new IOException("Import registry unavailable");
        // Validated ID has no slashes; prefix distinguishes files from folders.
        return registry.resolve(id.replace(':', '-') + ".sha256");
    }

    /** Cheap UI check; content verification is deliberately done only on deletion. */
    public static boolean registered(Path gameDirectory, String id) {
        if (!isImported(id)) return false;
        try {
            Path path = record(LocalTrackLibrary.directory(gameDirectory), id, false);
            LocalTrackLibrary.verifyFile(path);
            return Files.size(path) == 64;
        } catch (IOException | RuntimeException e) { return false; }
    }

    private static String fingerprint(Path target, boolean folder) throws IOException {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            var members = folder ? checkedMembers(target).stream().sorted().toList() : List.of(target);
            long total = 0;
            for (Path member : members) {
                LocalTrackLibrary.verifyFile(member);
                if (folder) {
                    byte[] name = member.getFileName().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    digest.update(java.nio.ByteBuffer.allocate(4).putInt(name.length).array());
                    digest.update(name);
                }
                long size = Files.size(member);
                digest.update(java.nio.ByteBuffer.allocate(8).putLong(size).array());
                if (size > LocalTrackLibrary.MAX_MEDIA_BYTES - total) throw new IOException("Import exceeds fingerprint limit");
                try (var in = Files.newInputStream(member, LinkOption.NOFOLLOW_LINKS)) {
                    byte[] buffer = new byte[65536];
                    long read = 0;
                    for (int n; (n = in.read(buffer)) != -1;) {
                        read += n;
                        if (read > size) throw new IOException("Import changed during verification");
                        digest.update(buffer, 0, n);
                    }
                    if (read != size) throw new IOException("Import changed during verification");
                }
                total += size;
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException e) { throw new IOException("SHA-256 unavailable", e); }
    }

    /** Called only by the importer, on its unpublished, validated staging output. */
    static Path register(Path root, String id, Path staged) throws IOException {
        Path path = record(root, id, true);
        String hash = fingerprint(staged, id.startsWith("folder:"));
        Files.writeString(path, hash, java.nio.charset.StandardCharsets.US_ASCII,
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        return path;
    }

    private static String registeredHash(Path root, String id) throws IOException {
        Path path = record(root, id, false);
        LocalTrackLibrary.verifyFile(path);
        try (var in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            String hash = new String(in.readNBytes(65), java.nio.charset.StandardCharsets.US_ASCII);
            if (!hash.matches("[0-9a-f]{64}")) throw new IOException("Invalid import record");
            return hash;
        }
    }

    private static void verifyFingerprint(Path target, boolean folder, String expected) throws IOException {
        if (!expected.equals(fingerprint(target, folder))) throw new IOException("Import has been modified");
    }

    /** Delete only a confirmed import. For a folder, isolate it atomically,
     * revalidate its complete contents, and never recurse into subdirectories. */
    public static void delete(Path gameDirectory, String id) throws IOException {
        if (!isImported(id)) throw new IOException("Not an imported item");
        Path root = LocalTrackLibrary.directory(gameDirectory).toRealPath();
        boolean folder = id.startsWith("folder:");
        Path target = root.resolve(id.substring(folder ? 7 : 5)).normalize();
        if (!root.equals(target.getParent())) throw new IOException("Invalid import path");
        String expected = registeredHash(root, id);
        verifyFingerprint(target, folder, expected);
        Path staging = Files.createTempDirectory(root, ".mte-import-delete-");
        Path isolated = staging.resolve("item");
        try {
            Files.move(target, isolated, StandardCopyOption.ATOMIC_MOVE);
            try {
                verifyFingerprint(isolated, folder, expected);
                if (folder) for (Path member : checkedMembers(isolated)) Files.delete(member);
                Files.delete(isolated);
                Files.deleteIfExists(record(root, id, false));
            } catch (IOException | RuntimeException e) {
                if (Files.exists(isolated, LinkOption.NOFOLLOW_LINKS)) {
                    try { Files.move(isolated, target); }
                    catch (IOException restoreFailure) { e.addSuppressed(restoreFailure); }
                }
                throw e;
            }
        } finally {
            if (!Files.exists(isolated, LinkOption.NOFOLLOW_LINKS)) Files.deleteIfExists(staging);
        }
    }
}
