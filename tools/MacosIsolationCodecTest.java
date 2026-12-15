// SPDX-License-Identifier: Apache-2.0
import io.github.pima95.musictoastenhanced.audio.BundledFfmpeg;
import io.github.pima95.musictoastenhanced.audio.OggVorbisDuration;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import java.io.BufferedInputStream;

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
            for (String name : java.util.List.of("out-mp3.ogg", "out-wav.ogg", "out-mp4.ogg", "out-mov.ogg")) {
                Path output = root.resolve(name);
                if (Files.size(output) > 1024 * 1024) throw new AssertionError("Output too large");
                try (var in = new BufferedInputStream(Files.newInputStream(output))) {
                    double duration = OggVorbisDuration.read(in);
                    double expected = name.equals("out-mp4.ogg") || name.equals("out-mov.ogg") ? 1.0 : 0.25;
                    if (!Double.isFinite(duration) || Math.abs(duration - expected) > 0.15)
                        throw new AssertionError("Invalid isolated Vorbis: " + name + " " + duration);
                    System.out.println("macOS isolated " + name + ": validated duration " + duration);
                }
            }
            byte[] pcm = Files.readAllBytes(root.resolve("out-pcm.raw"));
            if (pcm.length < 16000 || pcm.length > 100000 || pcm.length % 4 != 0)
                throw new AssertionError("Invalid isolated stereo PCM length");
            boolean nonzero = false;
            for (byte b : pcm) if (b != 0) { nonzero = true; break; }
            if (!nonzero) throw new AssertionError("Unexpected silent PCM");
            try (var in = new BufferedInputStream(Files.newInputStream(root.resolve("out-seek.wav")));
                 var stream = javax.sound.sampled.AudioSystem.getAudioInputStream(in)) {
                var format = stream.getFormat();
                double duration = stream.getFrameLength() / (double) format.getFrameRate();
                if (!javax.sound.sampled.AudioFormat.Encoding.PCM_SIGNED.equals(format.getEncoding())
                        || format.getChannels() != 2 || format.getSampleRate() != 44100
                        || format.getSampleSizeInBits() != 16 || format.isBigEndian()
                        || !Double.isFinite(duration) || Math.abs(duration - 0.25) > 0.15
                        || stream.readNBytes(4096).length != 4096)
                    throw new AssertionError("Invalid seekable WAV output");
                System.out.println("macOS isolated fd output: validated WAV header and PCM duration " + duration);
            }
            System.out.println("macOS actual packaged FFmpeg pipe and seekable descriptor conversion feasibility passed");
        } finally {
            for (String name : java.util.List.of("input.mp3","input.wav","out-mp3.ogg","out-wav.ogg","out-pcm.raw","out-mp4.ogg","out-mov.ogg","out-seek.wav"))
                Files.deleteIfExists(root.resolve(name));
            Files.delete(root);
        }
    }
}
