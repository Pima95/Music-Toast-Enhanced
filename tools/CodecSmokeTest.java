// SPDX-License-Identifier: Apache-2.0
import io.github.pima95.musictoastenhanced.audio.FfmpegDecoder;
import io.github.pima95.musictoastenhanced.audio.BundledFfmpeg;
import io.github.pima95.musictoastenhanced.audio.OggVorbisDuration;
import io.github.pima95.musictoastenhanced.music.LocalTrackLibrary;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Real-media regression using packaged FFmpeg or an explicitly configured development executable. */
public class CodecSmokeTest {
    // Original synthetic tone; no MP3 encoder needed on the test host.
    private static final String MP3_FIXTURE = "SUQzBAAAAAAAIlRTU0UAAAAOAAADTGF2ZjYxLjcuMTAzAAAAAAAAAAAAAAD/4zjAAAAAAAAAAAAASW5mbwAAAA8AAAAGAAACiABxcXFxcXFxcXFxcXFxcXFxjo6Ojo6Ojo6Ojo6Ojo6Ojo6qqqqqqqqqqqqqqqqqqqqqx8fHx8fHx8fHx8fHx8fHx8fj4+Pj4+Pj4+Pj4+Pj4+Pj4/////////////////////8AAAAATGF2YzYxLjE5AAAAAAAAAAAAAAAAJANwAAAAAAAAAogbFf3FAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAD/4xjEAAxIkpR5TwAABAkoAve973ve9KUpSlKUve79/ffvEqny3i3ibi5lzVYbEAIBisH3//5T39H+BDnP9ComhzhZxDf8ZUT/4xjECQ7w8pABlFAAKjlCFv8G3g/UD3IAMqIk4B8TAcyOsDvUw98CUAqAqKwihFf/kI9HpEPh8Cv+EgaEoSBq///+TQdEDYL/4xjECAyYpkQB1gAAg6YCIAAMDYQgMLYSgMMI9gMY/9gMqQ6AMUIPgMFIKgFALhfMBQAoZFHA9f///izADACBmQMAYBQMCgH/4xjEEA0YpjwBVgAAQCgSQMU42wMhp6wOovGwN/QmAUAsAKCsDBOAMA0BoKADMRNiCgDMXDCDDANmNS8YlH9BY5AuccQgjXn/4xjEFhIpHq2RlFAAPj2APBDnkOC/QGJCCAdVqnvgRAIhfAtCWKi//yw2JR6UIzy3/SFWGgk3/1mQqKIc3/9dCnAIzaqvFCr/4xjECAqoqbw5wxgAkwpqpquzMdDAQEYUBEwMAgKkwEFQ34iPCVx7/O/7P87//0pMQU1FMy4xMDCqqqqqqqqqqqqqqqqqqqo=";

    public static void main(String[] args) throws Exception {
        Path game = Files.createTempDirectory("mte-codecs");
        try {
            Path root = LocalTrackLibrary.directory(game);
            String executable = FfmpegDecoder.executable(game);
            if (Boolean.getBoolean("musictoastenhanced.requireBundled") && !BundledFfmpeg.owns(executable))
                throw new AssertionError("System decoder used instead of packaged decoder");
            String expectedPlatform = System.getProperty("musictoastenhanced.expectedCodecPlatform", "");
            if (!expectedPlatform.isEmpty() && (!BundledFfmpeg.owns(executable)
                    || !expectedPlatform.equals(BundledFfmpeg.platform())))
                throw new AssertionError("Wrong packaged architecture: expected " + expectedPlatform
                        + ", actual " + BundledFfmpeg.platform());
            System.out.println("Codec backend: " + (BundledFfmpeg.owns(executable) ? "bundled " + BundledFfmpeg.platform() : "external"));
            // Trusted, already selected executable: capture actual version, build flags and library versions.
            var version = new ProcessBuilder(executable, "-version").inheritIO();
            BundledFfmpeg.configure(version, executable);
            var probe = version.start();
            try {
                if (!probe.waitFor(15, java.util.concurrent.TimeUnit.SECONDS) || probe.exitValue() != 0)
                    throw new AssertionError("Decoder version probe failed");
            } finally { if (probe.isAlive()) probe.destroyForcibly(); }
            Path invalid = Files.writeString(root.resolve("invalid.ogg"), "Not an audio file.");
            try {
                Path unexpected = FfmpegDecoder.convert(new LocalTrackLibrary.Source(invalid, null), game);
                Files.deleteIfExists(unexpected);
                throw new AssertionError("Invalid media unexpectedly converted");
            } catch (java.io.IOException expected) {
                System.out.println("Invalid media rejected");
            }
            if ("windows-appcontainer".equals(System.getProperty("musictoastenhanced.decoderIsolation"))) {
                String key = "musictoastenhanced.windowsHelperSha256", previous = System.getProperty(key);
                Path valid = root.resolve("helper-rejection.mp3");
                writeMp3Fixture(valid);
                try {
                    System.setProperty(key, "0".repeat(64));
                    try {
                        Path unexpected = FfmpegDecoder.convert(new LocalTrackLibrary.Source(valid, null), game);
                        Files.deleteIfExists(unexpected);
                        throw new AssertionError("Wrong Windows helper hash accepted");
                    } catch (java.io.IOException expected) {
                        if (!expected.getMessage().contains("Windows helper hash mismatch")) throw expected;
                    }
                    System.out.println("Windows isolation refused incorrect helper hash without compatibility fallback");
                } finally {
                    if (previous == null) System.clearProperty(key); else System.setProperty(key, previous);
                    Files.deleteIfExists(valid);
                }
            }
            for (String extension : List.of("mp3", "mp4", "mov")) {
                Path media = root.resolve("Test file " + extension + "." + extension);
                if (extension.equals("mp3")) {
                    writeMp3Fixture(media);
                } else {
                    var builder = new ProcessBuilder(executable, "-nostdin", "-loglevel", "error", "-y",
                            "-f", "lavfi", "-i", "sine=frequency=440:duration=1.5", "-c:a", "aac", media.toString());
                    BundledFfmpeg.configure(builder, executable);
                    var process = builder.inheritIO().start();
                    if (process.waitFor() != 0) throw new AssertionError("Fixture generation failed: " + extension);
                }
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
            // Reproduce the imported-OGG lifecycle: normalize once, save, then
            // prepare that saved file again. Also exercise the PCM fallback.
            Path first = FfmpegDecoder.convert(new LocalTrackLibrary.Source(root.resolve("Test file mov.mov"), null), game);
            Path imported = root.resolve("MTE-imported.ogg");
            try { Files.copy(first, imported); }
            finally { Files.deleteIfExists(first); }
            var importedSource = new LocalTrackLibrary.Source(imported, null);
            var nativeOgg = FfmpegDecoder.snapshotNative(importedSource, () -> false);
            if (nativeOgg == null || !nativeOgg.vorbis() || Files.mismatch(imported, nativeOgg.file()) != -1
                    || Math.abs(nativeOgg.duration() - 1.5) > 0.20)
                throw new AssertionError("Native OGG snapshot failed");
            Files.delete(nativeOgg.file());
            Path nativeZip = root.resolve("native.zip");
            try (var zip = new ZipOutputStream(Files.newOutputStream(nativeZip))) {
                zip.putNextEntry(new ZipEntry("Music/test.ogg"));
                Files.copy(imported, zip);
                zip.closeEntry();
            }
            var fromZip = FfmpegDecoder.snapshotNative(new LocalTrackLibrary.Source(nativeZip, "Music/test.ogg"), () -> false);
            if (fromZip == null || Files.mismatch(imported, fromZip.file()) != -1)
                throw new AssertionError("Native ZIP snapshot failed");
            Files.delete(fromZip.file());
            Path nativeWav = root.resolve("native.wav");
            writePcmFixture(nativeWav);
            var pcmNative = FfmpegDecoder.snapshotNative(new LocalTrackLibrary.Source(nativeWav, null), () -> false);
            if (pcmNative == null || pcmNative.vorbis() || Files.mismatch(nativeWav, pcmNative.file()) != -1
                    || Math.abs(pcmNative.duration() - 0.25) > 0.001)
                throw new AssertionError("Native WAV snapshot failed");
            Files.delete(pcmNative.file());
            Path damaged = root.resolve("damaged.ogg");
            byte[] data = Files.readAllBytes(imported);
            data[data.length - 1] ^= 1;
            Files.write(damaged, data);
            try {
                var bad = FfmpegDecoder.snapshotNative(new LocalTrackLibrary.Source(damaged, null), () -> false);
                if (bad != null) Files.delete(bad.file());
                throw new AssertionError("Native Ogg CRC corruption accepted");
            } catch (java.io.IOException expected) {}
            try {
                FfmpegDecoder.snapshotNative(importedSource, () -> true);
                throw new AssertionError("Cancelled native snapshot accepted");
            } catch (java.io.InterruptedIOException expected) {}
            System.out.println("Native OGG, ZIP OGG and canonical PCM WAV snapshots preserved original bytes; CRC and cancellation checks passed");
            // The experimental bundled Vorbis encoder can assert on a
            // previously encoded stream. This is precisely why runtime retries PCM.
            try { verify(importedSource, game); }
            catch (java.io.IOException e) {
                if (!e.getMessage().contains("l != csub")) throw e;
                System.out.println("Known bundled Vorbis re-encode assertion; verifying PCM recovery");
            }
            Path wave = FfmpegDecoder.convertPcm(importedSource, game);
            try (var in = new java.io.BufferedInputStream(Files.newInputStream(wave));
                 var pcm = javax.sound.sampled.AudioSystem.getAudioInputStream(in)) {
                var format = pcm.getFormat();
                if (format.getChannels() != 2 || format.getSampleSizeInBits() != 16
                        || format.getSampleRate() != 44100 || pcm.readNBytes(4096).length != 4096
                        || Math.abs(pcm.getFrameLength() / (double)format.getFrameRate() - 1.5) > 0.20)
                    throw new AssertionError("Imported OGG PCM compatibility fallback failed");
                System.out.println("Imported OGG: PCM compatibility fallback passed");
                io.github.pima95.musictoastenhanced.audio.DecodedOutputTest.verify(imported, wave, root);
            } finally { Files.deleteIfExists(wave); }
            System.out.println("MP3, MP4, MOV, ZIP MOV and imported OGG conversion passed");
            // Only synthetic conversions in this JVM; all explicitly deleted output files
            // and copied inputs must have been removed from the current session.
            try (var files = Files.list(wave.getParent())) {
                if (files.findAny().isPresent()) throw new AssertionError("Temporary conversion files remain");
            }
            System.out.println("Temporary conversion cleanup passed");
            // Cancel during the first copied input (not a synthetic assertion alone).
            var checks = new java.util.concurrent.atomic.AtomicInteger();
            try {
                FfmpegDecoder.convert(importedSource, game, () -> checks.incrementAndGet() >= 3);
                throw new AssertionError("Cancelled conversion unexpectedly completed");
            } catch (java.io.InterruptedIOException expected) {}
            try (var files = Files.list(wave.getParent())) {
                if (files.findAny().isPresent()) throw new AssertionError("Cancelled conversion left temporary files");
            }
            // A second cancellation after actual process launch exercises the native
            // process cleanup path, whether the short fixture has finished or not.
            var launchChecks = new java.util.concurrent.atomic.AtomicInteger();
            try {
                FfmpegDecoder.convert(importedSource, game, () -> launchChecks.incrementAndGet() >= 6);
                throw new AssertionError("Post-launch cancellation unexpectedly completed");
            } catch (java.io.InterruptedIOException expected) {}
            try (var files = Files.list(wave.getParent())) {
                if (files.findAny().isPresent()) throw new AssertionError("Post-launch cancellation left temporary files");
            }
            // Following conversion must still work; cancellation is per request.
            Path after = FfmpegDecoder.convertPcm(importedSource, game);
            Files.delete(after);
            System.out.println("Cancelled conversion cleanup and subsequent decoder recovery passed");
        } finally {
            try (var files = Files.walk(game)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }
        }
    }
    static void writePcmFixture(Path path) throws Exception {
        int frames = 11025, data = frames * 2;
        var b = java.nio.ByteBuffer.allocate(44 + data).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        var ascii = java.nio.charset.StandardCharsets.US_ASCII;
        b.put("RIFF".getBytes(ascii)).putInt(36 + data).put("WAVEfmt ".getBytes(ascii))
                .putInt(16).putShort((short)1).putShort((short)1).putInt(44100).putInt(88200)
                .putShort((short)2).putShort((short)16).put("data".getBytes(ascii)).putInt(data);
        for (int i = 0; i < frames; i++) b.putShort((short)(Math.sin(i * 2 * Math.PI * 440 / 44100) * 4000));
        Files.write(path, b.array(), StandardOpenOption.CREATE_NEW);
    }

    static void writeMp3Fixture(Path media) throws Exception {
        byte[] fixture = Base64.getDecoder().decode(MP3_FIXTURE);
        String hash = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(fixture));
        if (!hash.equals("b0375fda71a79201d4c7f1d8fdc775bf94cecf01c89631e300c3044d94d44c40"))
            throw new AssertionError("Corrupt MP3 test fixture: " + hash);
        Files.write(media, fixture, StandardOpenOption.CREATE_NEW);
    }

    private static void verify(LocalTrackLibrary.Source source, Path game) throws Exception {
        Path converted = FfmpegDecoder.convert(source, game);
        try (var in = Files.newInputStream(converted)) {
            double duration = OggVorbisDuration.read(in);
            double expected = source.extension().equals("mp3") ? 0.25 : 1.5;
            if (!Double.isFinite(duration) || Math.abs(duration - expected) > 0.20 || duration <= 0)
                throw new AssertionError("Bad Vorbis duration: " + source.name() + " = " + duration);
            System.out.println(source.name() + ": Vorbis, " + duration + "s");
        } finally { Files.deleteIfExists(converted); }
    }
}
