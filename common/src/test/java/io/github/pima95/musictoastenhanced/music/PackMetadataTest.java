// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import io.github.pima95.musictoastenhanced.gui.PackIconImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Comparator;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;

/** Offline metadata and icon checks using disposable folders, ZIPs and thin PNGs. */
final class PackMetadataTest {
    private PackMetadataTest() {}

    static void run() {
        try {
            Path game = Files.createTempDirectory("mte-pack-check-").toRealPath();
            try {
                Path root = LocalTrackLibrary.directory(game);
                Path folder = Files.createDirectory(root.resolve("Album"));
                Files.writeString(folder.resolve("Song.mp3"), "fixture");
                var pack = LocalTrackLibrary.scan(game).getFirst();
                var source = pack.tracks().getFirst();
                if (!TrackMetadata.read(pack).isEmpty()) throw new AssertionError("Missing metadata");
                testTitles(source);

                Path metadata = folder.resolve("tracks.properties");
                String title = "Città";
                String header = "title.Song.mp3=" + title + "\n#";
                String exact = header + "x".repeat(65536 - header.getBytes(StandardCharsets.UTF_8).length);
                Files.writeString(metadata, exact);
                if (!TrackMetadata.title(TrackMetadata.read(pack), source).equals(title))
                    throw new AssertionError("Valid 64 KiB metadata");
                Files.writeString(metadata, "x", StandardOpenOption.APPEND);
                expectTooLarge(pack);
                Files.writeString(metadata, "title.Song.mp3=\\uZZZZ");
                try {
                    TrackMetadata.read(pack);
                    throw new AssertionError("Malformed property escape accepted");
                } catch (IllegalArgumentException expected) { /* LocalPlayback falls back to filenames. */ }

                Path archive = root.resolve("Album.zip");
                writeArchive(archive, "title.Song.mp3=Other\ntitle.disc/Song.mp3=Original");
                var zip = LocalTrackLibrary.scan(game).stream().filter(LocalTrackLibrary.Pack::archive)
                        .findFirst().orElseThrow();
                if (!TrackMetadata.title(TrackMetadata.read(zip), zip.tracks().getFirst()).equals("Original"))
                    throw new AssertionError("ZIP title must use the exact member name");
                writeArchive(archive, exact + "x");
                expectTooLarge(zip);

                for (boolean wide : new boolean[]{true, false}) {
                    if (PackIconImage.decode(icon(2048, wide)).length != PackIconImage.SIDE * PackIconImage.SIDE)
                        throw new AssertionError("Icon at the dimension limit");
                    byte[] oversized = icon(2049, wide);
                    try {
                        PackIconImage.decode(oversized);
                        throw new AssertionError("Oversized icon accepted");
                    } catch (IOException expected) {}
                }
            } finally {
                try (var files = Files.walk(game)) {
                    for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
                }
            }
        } catch (IOException e) { throw new AssertionError(e); }
        System.out.println("Folder and ZIP metadata limits, Unicode titles and icon dimension checks passed");
    }

    private static void testTitles(LocalTrackLibrary.Source source) {
        Properties properties = new Properties();
        String key = "title." + source.name();
        String note = Character.toString(0x1F3B5);
        for (int n : new int[]{158, 159, 160}) {
            String prefix = "A".repeat(n);
            properties.setProperty(key, prefix + note + "Z");
            String title = TrackMetadata.title(properties, source);
            if (!title.equals(n == 158 ? prefix + note : prefix) || !StandardCharsets.UTF_8.newEncoder().canEncode(title))
                throw new AssertionError("Split or lost character at the title limit");
        }
        properties.setProperty(key, "\u202E\n\u0085");
        if (!TrackMetadata.title(properties, source).equals("Song")) throw new AssertionError("Blank title");
        properties.setProperty(key, "A" + (char) 0xD800 + "B\u2028C\u2029D");
        if (!TrackMetadata.title(properties, source).equals("A B C D")) throw new AssertionError("Unsafe title");
    }

    private static void expectTooLarge(LocalTrackLibrary.Pack pack) throws IOException {
        try {
            TrackMetadata.read(pack);
            throw new AssertionError("Oversized metadata accepted");
        } catch (IOException expected) {
            if (!expected.getMessage().contains("64 KiB")) throw expected;
        }
    }

    private static void writeArchive(Path archive, String metadata) throws IOException {
        try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            zip.putNextEntry(new ZipEntry("disc/Song.mp3"));
            zip.write(1);
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("tracks.properties"));
            zip.write(metadata.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
    }

    private static byte[] icon(int side, boolean wide) throws IOException {
        var image = new BufferedImage(wide ? side : 1, wide ? 1 : side, BufferedImage.TYPE_INT_ARGB);
        var bytes = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", bytes)) throw new AssertionError("PNG writer required");
        return bytes.toByteArray();
    }
}
