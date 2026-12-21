// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import io.github.pima95.musictoastenhanced.audio.JavaAudioDecoder;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Explicit offline import. Never pass a URL to a decoder; publish only validated
 * converted audio, under new generated paths. No remote refresh or auto-play. */
public final class DirectMediaImport {
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static final long TOTAL = 256L * 1024 * 1024;
    private static final long STORAGE = 1024L * 1024 * 1024;
    private DirectMediaImport() {}
    public static boolean busy() { return BUSY.get(); }
    public enum Failure { NETWORK, TLS, DNS, TIMEOUT, HTTP, DECODE, STORAGE, INVALID }
    public record Result(Failure failure, int httpStatus, String decoderDiagnostic) {
        public Result(Failure failure, int httpStatus) { this(failure, httpStatus, ""); }
        public boolean ok() { return failure == null; }
    }
    private static final class ImportFailure extends IOException {
        final Failure failure;
        final int status;
        final String diagnostic;
        ImportFailure(Failure failure, int status) { this(failure, status, ""); }
        ImportFailure(Failure failure, int status, String diagnostic) {
            super(failure.name()); this.failure = failure; this.status = status; this.diagnostic = diagnostic;
        }
    }

    public static boolean start(String url, Path gameDirectory, java.util.function.Consumer<Result> completion) {
        if (!BUSY.compareAndSet(false, true)) return false;
        Thread worker = new Thread(() -> {
            Result result = new Result(Failure.INVALID, 0);
            try { importUrl(url, gameDirectory); result = new Result(null, 0); }
            catch (ImportFailure e) { result = new Result(e.failure, e.status, e.diagnostic); }
            catch (IOException | SecurityException e) { result = new Result(Failure.STORAGE, 0); }
            catch (RuntimeException ignored) { /* fixed diagnostic, no raw exception or URL */ }
            finally {
                BUSY.set(false);
                completion.accept(result);
            }
        }, "Music Toast HTTPS import");
        worker.setDaemon(true);
        worker.start();
        return true;
    }

    private static long download(URI uri, OutputStream out, long limit, long deadline) throws IOException {
        try { return SafeMediaUrl.download(uri, out, limit, deadline); }
        catch (SafeMediaUrl.HttpStatusException e) { throw new ImportFailure(Failure.HTTP, e.status()); }
        catch (javax.net.ssl.SSLException e) { throw new ImportFailure(Failure.TLS, 0); }
        catch (java.net.UnknownHostException e) { throw new ImportFailure(Failure.DNS, 0); }
        catch (java.net.SocketTimeoutException e) { throw new ImportFailure(Failure.TIMEOUT, 0); }
        catch (IOException e) { throw new ImportFailure(Failure.NETWORK, 0); }
    }

    private static String title(URI uri) {
        String leaf = uri.getPath().substring(uri.getPath().lastIndexOf('/') + 1);
        int dot = leaf.lastIndexOf('.');
        if (dot > 0) leaf = leaf.substring(0, dot);
        leaf = leaf.replaceAll("[^\\p{L}\\p{N} _.-]", "_").strip();
        if (leaf.length() > 70) leaf = leaf.substring(0, 70);
        return leaf.isBlank() ? "Music" : leaf;
    }

    static long addWithinLimit(long total, long bytes, long limit) throws IOException {
        if (limit < 0 || total < 0 || total > limit || bytes < 0 || bytes > limit - total)
            throw new IOException("Import storage quota reached");
        return total + bytes;
    }

    private static long existingStorage(Path root) throws IOException {
        // Count only our generated imports, never follow links or scan arbitrary trees.
        long total = 0;
        try (var children = Files.list(root)) {
            var entries = children.limit(4097).toList();
            if (entries.size() > 4096) throw new IOException("Too many track entries");
            for (Path child : entries) {
                if (!child.getFileName().toString().startsWith("MTE-")) continue;
                if (Files.isRegularFile(child, LinkOption.NOFOLLOW_LINKS))
                    total = addWithinLimit(total, Files.size(child), STORAGE);
                else if (Files.isDirectory(child, LinkOption.NOFOLLOW_LINKS)) {
                    if (!child.toRealPath().equals(child)) throw new IOException("Linked import folder");
                    try (var files = Files.list(child)) {
                        var members = files.limit(17).toList();
                        if (members.size() > 16) throw new IOException("Import storage limit");
                        for (Path file : members) if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                            total = addWithinLimit(total, Files.size(file), STORAGE);
                    }
                }
                if (total >= STORAGE) throw new IOException("Import storage quota reached");
            }
        }
        return total;
    }

    @FunctionalInterface
    interface Download {
        long transfer(URI uri, OutputStream out, long limit, long deadline) throws IOException;
    }
    static void importUrl(String raw, Path gameDirectory) throws IOException {
        importUrl(raw, gameDirectory, DirectMediaImport::download);
    }
    // Package-private offline regression seam. The public worker always uses
    // SafeMediaUrl through download(), including its DNS/TLS/redirect controls.
    static void importUrl(String raw, Path gameDirectory, Download transport) throws IOException {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.MINUTES.toNanos(5);
        URI uri = SafeMediaUrl.parse(raw);
        Path root = LocalTrackLibrary.directory(gameDirectory).toRealPath();
        long used = existingStorage(root);
        boolean group = SafeMediaUrl.playlist(uri);
        List<URI> tracks;
        if (group) {
            var content = new ByteArrayOutputStream();
            transport.transfer(uri, content, SafeMediaUrl.PLAYLIST_LIMIT, deadline);
            try { tracks = SafeMediaUrl.parsePlaylist(uri, content.toByteArray()); }
            catch (IOException e) { throw new ImportFailure(Failure.INVALID, 0); }
        } else tracks = List.of(uri);

        String name = "MTE-" + title(uri) + "-" + UUID.randomUUID().toString().substring(0, 8);
        long downloaded = 0, convertedBytes = 0;
        try (var staging = new ImportStage(root)) {
            Path stage = staging.directory;
            Path result = staging.result;
            int index = 0;
            String singleExtension = ".wav";
            for (URI track : tracks) {
                if (System.nanoTime() - deadline >= 0) throw new ImportFailure(Failure.TIMEOUT, 0);
                Path input = stage.resolve("input." + SafeMediaUrl.extension(track));
                Path converted = null;
                try {
                    try (var out = staging.create(input)) {
                        downloaded += transport.transfer(track, out, Math.min(SafeMediaUrl.FILE_LIMIT, TOTAL - downloaded), deadline);
                    }
                    if (System.nanoTime() - deadline >= 0) throw new ImportFailure(Failure.TIMEOUT, 0);
                    String extension = ".wav";
                    try {
                        var source = new LocalTrackLibrary.Source(input, null);
                        io.github.pima95.musictoastenhanced.audio.NativeAudioFormat.Snapshot snapshot;
                        try { snapshot = JavaAudioDecoder.snapshotNative(source, deadline, () -> false); }
                        catch (IOException incompatible) {
                            if (!source.extension().equals("wav") || incompatible instanceof InterruptedIOException || incompatible instanceof JavaAudioDecoder.ConversionTimeoutException) throw incompatible;
                            snapshot = null;
                        }
                        if (snapshot != null) {
                            converted = snapshot.file();
                            if (snapshot.vorbis()) extension = ".ogg";
                        } else converted = JavaAudioDecoder.convert(source, gameDirectory, deadline);
                    }
                    catch (JavaAudioDecoder.ConversionTimeoutException e) { throw new ImportFailure(Failure.TIMEOUT, 0); }
                    catch (IOException | RuntimeException e) { throw new ImportFailure(Failure.DECODE, 0, JavaAudioDecoder.exitDiagnostic(e)); }
                    if (System.nanoTime() - deadline >= 0) throw new ImportFailure(Failure.TIMEOUT, 0);
                    // Native snapshots and decoded PCM are validated before publication.
                    convertedBytes = addWithinLimit(convertedBytes, Files.size(converted), TOTAL);
                    addWithinLimit(used, convertedBytes, STORAGE);
                    singleExtension = extension;
                    String fileName = group ? String.format(Locale.ROOT, "%02d - %s%s", ++index, title(track), extension) : name + extension;
                    try (var in = new LocalTrackLibrary.Source(converted, null).open();
                         var out = staging.create(result.resolve(fileName))) {
                        in.transferTo(out); // bounded source, CREATE_NEW, no replacement
                    }
                } finally {
                    try { staging.remove(input); }
                    finally { if (converted != null) Files.deleteIfExists(converted); }
                }
            }
            if (System.nanoTime() - deadline >= 0) throw new ImportFailure(Failure.TIMEOUT, 0);
            if (!LocalTrackLibrary.directory(gameDirectory).toRealPath().equals(root)) throw new IOException("Tracks directory changed");
            // Recheck immediately before publication; other applications may have added imports.
            addWithinLimit(existingStorage(root), convertedBytes, STORAGE);
            Path staged = group ? result : result.resolve(name + singleExtension);
            Path destination = root.resolve(group ? name : name + singleExtension);
            String id = (group ? "folder:" : "file:") + destination.getFileName();
            if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Import already exists");
            Path record = ImportedMedia.register(root, id, staged);
            boolean published = false;
            try {
                // No REPLACE_EXISTING: a collision must never overwrite a local file.
                Files.move(staged, destination);
                published = true;
            } finally {
                if (!published) Files.deleteIfExists(record);
            }
        }
    }
}
