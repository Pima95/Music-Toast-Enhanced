// SPDX-License-Identifier: Apache-2.0
import io.github.pima95.musictoastenhanced.audio.BundledFfmpeg;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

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
            CodecSmokeTest.writeOggFixture(root.resolve("input.ogg"));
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
            for (String extension : List.of("mp3", "mp4", "mov", "ogg")) {
                CodecSmokeTest.verifyPcm(root.resolve("out-" + extension + ".wav"), extension.equals("mp3") ? 0.25 : 1.5);
            }
            System.out.println("Windows packaged decoder AppContainer compatibility passed (development fixture only)");
        } finally {
            // Fixed generated names; no recursive sweep, no user media.
            for (String filename : List.of("input.mp3", "input.mp4", "input.mov", "input.ogg",
                    "out-mp3.wav", "out-mp4.wav", "out-mov.wav", "out-ogg.wav"))
                Files.deleteIfExists(root.resolve(filename));
            Files.delete(root);
        }
    }
}
