// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import io.github.pima95.musictoastenhanced.audio.FfmpegDecoder;
import io.github.pima95.musictoastenhanced.audio.OggVorbisDuration;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Explicit offline import. Never pass a URL to FFmpeg; publish only validated
 * converted audio, under new generated paths. No remote refresh or auto-play. */
public final class DirectMediaImport {
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static final long TOTAL = 256L * 1024 * 1024;
    private static final long STORAGE = 1024L * 1024 * 1024;
    private DirectMediaImport() {}
    public static boolean busy() { return BUSY.get(); }
    public static boolean start(String url, Path gameDirectory, java.util.function.Consumer<Boolean> completion) {
        if (!BUSY.compareAndSet(false, true)) return false;
        Thread worker = new Thread(() -> {
            boolean ok = false;
            try { importUrl(url, gameDirectory); ok = true; }
            catch (IOException | RuntimeException ignored) {
                // Never log signed URLs, query strings, response data or remote names.
            } finally { BUSY.set(false); completion.accept(ok); }
        }, "Music Toast HTTPS import");
        worker.setDaemon(true);
        worker.start();
        return true;
    }

    private static String title(URI uri) {
        String leaf = uri.getPath().substring(uri.getPath().lastIndexOf('/') + 1);
        int dot = leaf.lastIndexOf('.');
        if (dot > 0) leaf = leaf.substring(0, dot);
        leaf = leaf.replaceAll("[^\\p{L}\\p{N} _.-]", "_").strip();
        if (leaf.length() > 70) leaf = leaf.substring(0, 70);
        return leaf.isBlank() ? "Music" : leaf;
    }

    private static long existingStorage(Path root) throws IOException {
        // Count only our generated imports, never follow links or scan arbitrary trees.
        long total = 0;
        try (var children = Files.list(root)) {
            var entries = children.limit(4097).toList();
            if (entries.size() > 4096) throw new IOException("Too many track entries");
            for (Path child : entries) {
                if (!child.getFileName().toString().startsWith("MTE-")) continue;
                if (Files.isRegularFile(child, LinkOption.NOFOLLOW_LINKS)) total += Files.size(child);
                else if (Files.isDirectory(child, LinkOption.NOFOLLOW_LINKS)) {
                    try (var files = Files.list(child)) {
                        var members = files.limit(17).toList();
                        if (members.size() > 16) throw new IOException("Import storage limit");
                        for (Path file : members) if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                            total += Files.size(file);
                    }
                }
                if (total >= STORAGE) throw new IOException("Import storage quota reached");
            }
        }
        return total;
    }

    static void importUrl(String raw, Path gameDirectory) throws IOException {
        URI uri = SafeMediaUrl.parse(raw);
        Path root = LocalTrackLibrary.directory(gameDirectory).toRealPath();
        long used = existingStorage(root);
        boolean group = SafeMediaUrl.playlist(uri);
        List<URI> tracks;
        if (group) {
            var content = new ByteArrayOutputStream();
            SafeMediaUrl.download(uri, content, SafeMediaUrl.PLAYLIST_LIMIT);
            tracks = SafeMediaUrl.parsePlaylist(uri, content.toByteArray());
        } else tracks = List.of(uri);

        String name = "MTE-" + title(uri) + "-" + UUID.randomUUID().toString().substring(0, 8);
        Path stage = Files.createTempDirectory(root, ".mte-import-");
        Path result = stage.resolve("result");
        Files.createDirectory(result);
        long downloaded = 0, convertedBytes = 0;
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.MINUTES.toNanos(5);
        try {
            int index = 0;
            for (URI track : tracks) {
                if (System.nanoTime() - deadline >= 0) throw new IOException("Import timed out");
                Path input = stage.resolve("input." + SafeMediaUrl.extension(track));
                Path converted = null;
                try {
                    try (var out = Files.newOutputStream(input, StandardOpenOption.CREATE_NEW)) {
                        downloaded += SafeMediaUrl.download(track, out, Math.min(SafeMediaUrl.FILE_LIMIT, TOTAL - downloaded));
                    }
                    converted = FfmpegDecoder.convert(new LocalTrackLibrary.Source(input, null), gameDirectory);
                    double duration;
                    try (var in = new BufferedInputStream(Files.newInputStream(converted))) { duration = OggVorbisDuration.read(in); }
                    if (!Double.isFinite(duration) || duration <= 0 || duration > 7200) throw new IOException("Invalid or oversized audio");
                    convertedBytes += Files.size(converted);
                    if (convertedBytes > TOTAL || used + convertedBytes > STORAGE) throw new IOException("Import storage quota reached");
                    String fileName = group ? String.format(Locale.ROOT, "%02d - %s.ogg", ++index, title(track)) : name + ".ogg";
                    Files.copy(converted, result.resolve(fileName)); // no replacement
                } finally {
                    Files.deleteIfExists(input);
                    if (converted != null) Files.deleteIfExists(converted);
                }
            }
            if (!LocalTrackLibrary.directory(gameDirectory).toRealPath().equals(root)) throw new IOException("Tracks directory changed");
            if (group) Files.move(result, root.resolve(name), StandardCopyOption.ATOMIC_MOVE);
            else Files.move(result.resolve(name + ".ogg"), root.resolve(name + ".ogg"), StandardCopyOption.ATOMIC_MOVE);
        } finally {
            // Generated staging tree only, no FOLLOW_LINKS.
            try (var paths = Files.walk(stage)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
}
