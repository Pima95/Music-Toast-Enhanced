// SPDX-License-Identifier: Apache-2.0
import io.github.pima95.musictoastenhanced.audio.BundledFfmpeg;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;

/** Actual verified packaged decoder, copied into a development-only signed app. */
public final class MacosIsolationCodecTest {
    public static void main(String[] args) throws Exception {
        String platform = BundledFfmpeg.platform();
        if (args.length != 1 || platform == null || !platform.startsWith("macosx-"))
            throw new AssertionError("Expected macOS and trusted local test script");
        Path decoder = BundledFfmpeg.resolve();
        if (decoder == null || !BundledFfmpeg.owns(decoder.toString()))
            throw new AssertionError("Verified packaged decoder missing");
        Path script = Path.of(args[0]).toRealPath();
        Path root = Files.createTempDirectory("mte-macos-codec-test-").toRealPath();
        try {
            CodecSmokeTest.writeMp3Fixture(root.resolve("input.mp3"));
            CodecSmokeTest.writePcmFixture(root.resolve("input.wav"));
            CodecSmokeTest.writeOggFixture(root.resolve("input.ogg"));
            var builder = new ProcessBuilder("python3", script.toString(),
                    decoder.toRealPath().toString(), root.toString()).inheritIO();
            Process process = builder.start();
            try {
                if (!process.waitFor(180, TimeUnit.SECONDS) || process.exitValue() != 0)
                    throw new AssertionError("macOS actual codec feasibility failed or timed out");
            } finally {
                if (process.isAlive()) {
                    process.destroyForcibly();
                    process.waitFor(5, TimeUnit.SECONDS);
                }
            }
            for (String name : java.util.List.of("out-mp3.raw", "out-wav.raw", "out-mp4.raw", "out-mov.raw", "out-ogg.raw")) {
                Path output = root.resolve(name);
                long length = Files.size(output);
                double expected = name.equals("out-mp3.raw") || name.equals("out-wav.raw") ? 0.25 : 1.0;
                if (length <= 0 || length > 1024 * 1024 || length % 4 != 0
                        || Math.abs(length / 176400.0 - expected) > 0.15)
                    throw new AssertionError("Invalid isolated PCM duration");
                boolean nonzero = false;
                for (byte value : Files.readAllBytes(output)) if (value != 0) { nonzero = true; break; }
                if (!nonzero) throw new AssertionError("Silent isolated PCM");
                System.out.println("macOS isolated " + name + ": validated PCM duration " + length / 176400.0);
            }
            CodecSmokeTest.verifyPcm(root.resolve("out-seek.wav"), 1.0);
            System.out.println("macOS actual packaged FFmpeg pipe and seekable descriptor conversion feasibility passed");
        } finally {
            for (String name : java.util.List.of("input.mp3","input.wav","input.ogg","out-mp3.raw","out-wav.raw","out-ogg.raw","out-mp4.raw","out-mov.raw","out-seek.wav"))
                Files.deleteIfExists(root.resolve(name));
            Files.delete(root);
        }
    }
}
