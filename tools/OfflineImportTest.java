// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import io.github.pima95.musictoastenhanced.audio.FfmpegDecoder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;

/** Actual import publication, validation and deletion with synthetic offline response bodies.
 * HTTPS DNS/TLS/framing are independently tested; this does not contact a server. */
public final class OfflineImportTest {
    private OfflineImportTest() {}
    public static void verify(Path temp, Path mp3, Path ogg) throws Exception {
        Path game = Files.createDirectory(temp.resolve("import-regression"));
        Path root = LocalTrackLibrary.directory(game);
        String base = "https://media.example.org/";
        var valid = (DirectMediaImport.Download) (uri, out, limit, deadline) -> {
            byte[] content = switch (uri.getPath()) {
                case "/album.m3u" -> (base + "track.mp3\n" + base + "legacy.ogg\n").getBytes(StandardCharsets.UTF_8);
                case "/bad.m3u" -> (base + "track.mp3\n" + base + "bad.ogg\n").getBytes(StandardCharsets.UTF_8);
                case "/track.mp3" -> Files.readAllBytes(mp3);
                case "/legacy.ogg" -> Files.readAllBytes(ogg);
                case "/bad.ogg" -> "not an audio stream".getBytes(StandardCharsets.UTF_8);
                default -> throw new IOException("Unexpected fixture request");
            };
            if (content.length > limit || System.nanoTime() - deadline >= 0)
                throw new IOException("Fixture limit");
            out.write(content);
            return content.length;
        };
        DirectMediaImport.importUrl(base + "legacy.ogg", game, valid);
        try (var files = Files.list(root)) {
            Path wav = files.filter(p -> p.getFileName().toString().endsWith(".wav")).findFirst().orElseThrow();
            String id = "file:" + wav.getFileName();
            if (!ImportedMedia.registered(game, id)) throw new AssertionError("New WAV import not registered");
            nativeWav(wav);
            ImportedMedia.delete(game, id);
            if (Files.exists(wav)) throw new AssertionError("New WAV import not deleted");
        }
        DirectMediaImport.importUrl(base + "album.m3u", game, valid);
        try (var files = Files.list(root)) {
            Path album = files.filter(p -> p.getFileName().toString().startsWith("MTE-")).findFirst().orElseThrow();
            try (var members = Files.list(album)) {
                List<Path> paths = members.toList();
                if (paths.size() != 2) throw new AssertionError("Missing playlist output");
                for (Path path : paths) nativeWav(path);
            }
            String id = "folder:" + album.getFileName();
            if (!ImportedMedia.registered(game, id)) throw new AssertionError("New playlist not registered");
            ImportedMedia.delete(game, id);
        }
        try {
            DirectMediaImport.importUrl(base + "bad.m3u", game, valid);
            throw new AssertionError("Invalid playlist was published");
        } catch (IOException expected) {
            if (!"DECODE".equals(expected.getMessage())) throw expected;
        }
        // An invalid second track must leave no partial import, record or staging residue.
        try (var files = Files.list(root)) {
            if (files.anyMatch(p -> !p.getFileName().toString().equals(".mte-import-registry")))
                throw new AssertionError("Partial import or temporary files remain");
        }
        try (var records = Files.list(root.resolve(".mte-import-registry"))) {
            if (records.findAny().isPresent()) throw new AssertionError("Stale import registry record");
        }
        System.out.println("Offline HTTPS-import path: WAV single/playlist, legacy OGG normalization, native reuse, registered deletion and failed-playlist cleanup passed");
    }
    private static void nativeWav(Path path) throws Exception {
        if (!path.getFileName().toString().endsWith(".wav")) throw new AssertionError("Expected WAV import");
        var snapshot = FfmpegDecoder.snapshotNative(new LocalTrackLibrary.Source(path, null), () -> false);
        if (snapshot == null || snapshot.vorbis() || Files.mismatch(path, snapshot.file()) != -1)
            throw new AssertionError("New import requires another conversion");
        Files.delete(snapshot.file());
    }
}
