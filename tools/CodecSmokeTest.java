// SPDX-License-Identifier: Apache-2.0
import io.github.pima95.musictoastenhanced.audio.FfmpegDecoder;
import io.github.pima95.musictoastenhanced.audio.OggVorbisDuration;
import io.github.pima95.musictoastenhanced.music.LocalTrackLibrary;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Standalone real-media regression, not a catalog-only mock. Requires FFmpeg on PATH. */
public class CodecSmokeTest {
    public static void main(String[] args) throws Exception {
        Path game = Files.createTempDirectory("mte-codecs");
        try {
            Path root = LocalTrackLibrary.directory(game);
            String executable = FfmpegDecoder.executable(game);
            for (String extension : List.of("mp3", "mp4", "mov")) {
                Path media = root.resolve("Test file " + extension + "." + extension);
                var command = new ArrayList<>(List.of(executable, "-nostdin", "-loglevel", "error", "-y",
                        "-f", "lavfi", "-i", "sine=frequency=440:duration=1.5", "-c:a",
                        extension.equals("mp3") ? "libmp3lame" : "aac", media.toString()));
                var process = new ProcessBuilder(command).inheritIO().start();
                if (process.waitFor() != 0) throw new AssertionError("Fixture generation failed: " + extension);
                verify(new LocalTrackLibrary.Source(media, null), game);
                if (extension.equals("mov")) {
                    Path archive = root.resolve("Album.zip");
                    try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
                        zip.putNextEntry(new ZipEntry("Music/test.mov"));
                        Files.copy(media, zip);
                        zip.closeEntry();
                    }
                    verify(new LocalTrackLibrary.Source(archive, "Music/test.mov"), game);
                }
            }
            System.out.println("MP3, MP4, MOV and ZIP MOV conversion passed");
        } finally {
            try (var files = Files.walk(game)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }
        }
    }
    private static void verify(LocalTrackLibrary.Source source, Path game) throws Exception {
        Path converted = FfmpegDecoder.convert(source, game);
        try (var in = Files.newInputStream(converted)) {
            double duration = OggVorbisDuration.read(in);
            if (!Double.isFinite(duration) || duration < 1.3 || duration > 1.8)
                throw new AssertionError("Bad Vorbis duration: " + source.name() + " = " + duration);
            System.out.println(source.name() + ": Vorbis, " + duration + "s");
        } finally { Files.deleteIfExists(converted); }
    }
}
