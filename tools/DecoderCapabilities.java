// SPDX-License-Identifier: Apache-2.0
import io.github.pima95.musictoastenhanced.audio.BundledFfmpeg;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Audit only: run fixed informational commands on the SHA-256 verified bundled CLI.
 * No untrusted media, external executable override, network request or capability change. */
public final class DecoderCapabilities {
    private static final int LIMIT = 2 * 1024 * 1024;
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Expected report path and platform");
        String platform = BundledFfmpeg.platform();
        if (platform == null || (!args[1].isEmpty() && !platform.equals(args[1])))
            throw new AssertionError("Unexpected decoder platform");
        Path executable = BundledFfmpeg.resolve();
        if (executable == null || !BundledFfmpeg.owns(executable.toString()))
            throw new AssertionError("Verified bundled decoder required");
        var report = new StringBuilder("platform=" + platform + "\npackage=" + BundledFfmpeg.VERSION + "\n");
        for (String option : List.of("-version", "-buildconf", "-decoders", "-encoders",
                "-demuxers", "-muxers", "-protocols", "-filters", "-hwaccels")) {
            String result = capture(executable, option);
            if (option.equals("-version") && !result.contains("ffmpeg version 8.1.2"))
                throw new AssertionError("Unexpected FFmpeg version");
            report.append("\n=== ").append(option).append(" ===\n").append(result).append('\n');
        }
        Path output = Path.of(args[0]).toAbsolutePath().normalize();
        Files.createDirectories(output.getParent());
        Files.writeString(output, report, StandardCharsets.UTF_8);
        System.out.println("Verified bundled capability inventory: " + platform + ", 9 fixed probes");
    }
    private static String capture(Path executable, String option) throws Exception {
        var builder = new ProcessBuilder(executable.toString(), "-hide_banner", option)
                .redirectErrorStream(true);
        BundledFfmpeg.configure(builder, executable.toString());
        var process = builder.start();
        try {
            process.getOutputStream().close();
            var reader = new FutureTask<byte[]>(() -> {
                try (var in = process.getInputStream()) { return in.readNBytes(LIMIT + 1); }
            });
            Thread thread = new Thread(reader, "Decoder capability report");
            thread.setDaemon(true);
            thread.start();
            if (!process.waitFor(20, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new AssertionError("Capability command failed: " + option);
            byte[] data = reader.get(3, TimeUnit.SECONDS);
            if (data.length == 0 || data.length > LIMIT)
                throw new AssertionError("Capability output size: " + option);
            return new String(data, StandardCharsets.UTF_8);
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
        }
    }
}
