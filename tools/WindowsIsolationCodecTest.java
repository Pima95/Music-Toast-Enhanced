// SPDX-License-Identifier: Apache-2.0
import io.github.pima95.musictoastenhanced.audio.BundledFfmpeg;
import io.github.pima95.musictoastenhanced.audio.OggVorbisDuration;
import java.io.BufferedInputStream;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.*;

/** Development-only actual packaged decoder compatibility with Win32 AppContainer. */
public final class WindowsIsolationCodecTest {
    private static void run(ProcessBuilder builder, int seconds, String stage) throws Exception {
        Process process = builder.inheritIO().start();
        try {
            if (!process.waitFor(seconds, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new AssertionError(stage + " failed or timed out");
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        if (!"windows-x86_64".equals(BundledFfmpeg.platform()) || args.length != 1)
            throw new AssertionError("Expected Windows x64 and a trusted locally built probe");
        Path probe = Path.of(args[0]).toRealPath();
        if (!Files.isRegularFile(probe, LinkOption.NOFOLLOW_LINKS))
            throw new AssertionError("Native development probe missing");
        Path executable = BundledFfmpeg.resolve();
        if (executable == null || !BundledFfmpeg.owns(executable.toString()))
            throw new AssertionError("Verified packaged decoder missing");
        Path root = Files.createTempDirectory("mte-appcontainer-codecs-").toRealPath();
        try {
            CodecSmokeTest.writeMp3Fixture(root.resolve("input.mp3"));
            // Trusted generated sine only; generation is outside AppContainer.
            for (String extension : List.of("mp4", "mov")) {
                var builder = new ProcessBuilder(executable.toString(), "-nostdin", "-loglevel", "error", "-y",
                        "-f", "lavfi", "-i", "sine=frequency=440:duration=1.5",
                        "-c:a", "aac", root.resolve("input." + extension).toString());
                BundledFfmpeg.configure(builder, executable.toString(), root);
                run(builder, 15, "Synthetic fixture generation");
            }
            // Probe receives only this new synthetic tree and verified extracted decoder.
            run(new ProcessBuilder(probe.toString(), "--codec-probe",
                    executable.toAbsolutePath().toString(), root.toString()), 90, "AppContainer codec probe");
            for (String extension : List.of("mp3", "mp4", "mov")) {
                Path output = root.resolve("out-" + extension + ".ogg");
                try (var in = new BufferedInputStream(Files.newInputStream(output))) {
                    double duration = OggVorbisDuration.read(in);
                    double expected = extension.equals("mp3") ? 0.25 : 1.5;
                    if (!Double.isFinite(duration) || duration <= 0 || Math.abs(duration - expected) > 0.20)
                        throw new AssertionError("Invalid isolated Vorbis output: " + extension + " " + duration);
                    System.out.println("AppContainer " + extension + ": validated Vorbis duration " + duration + "s");
                }
            }
            try (var in = new BufferedInputStream(Files.newInputStream(root.resolve("out-pcm.wav")));
                 var audio = AudioSystem.getAudioInputStream(in)) {
                var format = audio.getFormat();
                double duration = audio.getFrameLength() / (double)format.getFrameRate();
                byte[] sample = audio.readNBytes(4096);
                if (!AudioFormat.Encoding.PCM_SIGNED.equals(format.getEncoding()) || format.getChannels() != 2
                        || format.getSampleRate() != 44100 || format.getSampleSizeInBits() != 16
                        || format.isBigEndian() || Math.abs(duration - 1.5) > 0.20 || sample.length != 4096)
                    throw new AssertionError("Invalid isolated PCM output");
                boolean nonzero = false;
                for (byte value : sample) if (value != 0) { nonzero = true; break; }
                if (!nonzero) throw new AssertionError("Isolated PCM fixture is silent");
                System.out.println("AppContainer imported OGG: validated PCM audio " + duration + "s");
            }
            System.out.println("Windows packaged decoder AppContainer compatibility passed (development fixture only)");
        } finally {
            // Fixed generated names; no recursive sweep, no user media.
            for (String filename : List.of("input.mp3", "input.mp4", "input.mov",
                    "out-mp3.ogg", "out-mp4.ogg", "out-mov.ogg", "out-pcm.wav"))
                Files.deleteIfExists(root.resolve(filename));
            Files.delete(root);
        }
    }
}
