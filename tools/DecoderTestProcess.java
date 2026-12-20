// SPDX-License-Identifier: Apache-2.0
import io.github.pima95.musictoastenhanced.audio.DecoderDiagnostics;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Bounded, diagnostic execution of fixed developer-only decoder probes. */
final class DecoderTestProcess {
    private static final int OUTPUT_LIMIT = 65536;
    private DecoderTestProcess() {}

    static String run(ProcessBuilder builder, String label, int seconds) throws Exception {
        if (seconds <= 0) throw new IllegalArgumentException("Positive deadline required");
        builder.redirectErrorStream(true);
        long started = System.nanoTime();
        Process process;
        try {
            process = builder.start();
        } catch (java.io.IOException e) {
            throw new AssertionError(label + " could not start (" + e.getClass().getSimpleName() + ")");
        }
        try {
            process.getOutputStream().close();
            var reader = new FutureTask<byte[]>(() -> {
                try (var in = process.getInputStream()) {
                    return in.readNBytes(OUTPUT_LIMIT + 1);
                }
            });
            Thread thread = new Thread(reader, "Decoder test output");
            thread.setDaemon(true);
            thread.start();
            if (!process.waitFor(seconds, TimeUnit.SECONDS)) {
                throw new AssertionError(label + " timed out after " + seconds + " seconds");
            }
            int status = process.exitValue();
            if (status != 0) {
                // Numeric/native status only; never dump raw process output on failure.
                throw new AssertionError(label + " failed: "
                        + DecoderDiagnostics.describe(status, false, new byte[0])
                        + ", elapsedMs=" + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
            }
            byte[] data;
            try {
                data = reader.get(5, TimeUnit.SECONDS);
            } catch (TimeoutException e) {
                throw new AssertionError(label + " output reader timed out");
            }
            if (data.length > OUTPUT_LIMIT) throw new AssertionError(label + " exceeded output limit");
            return new String(data, StandardCharsets.UTF_8);
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                if (!process.waitFor(5, TimeUnit.SECONDS))
                    throw new AssertionError(label + " could not terminate process");
            }
            process.getInputStream().close();
        }
    }
}
