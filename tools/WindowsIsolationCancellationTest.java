// SPDX-License-Identifier: Apache-2.0
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import java.util.List;

/** Controlled native cancellation regression; no arbitrary process or temp sweep. */
public final class WindowsIsolationCancellationTest {
    private static Path holdingMarker(Path root) throws Exception {
        try (var dirs = Files.list(root)) {
            for (Path dir : dirs.toList()) {
                if (!dir.getFileName().toString().startsWith("MusicToastEnhanced.Probe.")
                        || !Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) continue;
                Path marker = dir.resolve("hold.txt");
                try {
                    if (Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS)
                            && Files.size(marker) == 7 && Files.readString(marker).equals("holding"))
                        return marker;
                } catch (java.io.IOException busy) { /* writer may still be closing its handle */ }
            }
        }
        return null;
    }

    public static void main(String[] args) throws Exception {
        boolean forcedCrash = args.length == 2 && args[1].equals("--force-crash");
        if ((args.length != 1 && !forcedCrash) || !System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT).contains("win"))
            throw new AssertionError("Windows cancellation test requires trusted native helper");
        Path helper = Path.of(args[0]).toRealPath();
        if (!Files.isRegularFile(helper, LinkOption.NOFOLLOW_LINKS)) throw new AssertionError("Helper missing");
        Path root = Files.createTempDirectory("mte-native-cancel-test-").toRealPath();
        Path log = root.resolve("broker.log");
        Process broker = null;
        boolean clean = false;
        boolean crashVerified = false;
        try {
            var builder = new ProcessBuilder(helper.toString(), "--cancel-probe")
                    .redirectErrorStream(true).redirectOutput(log.toFile());
            builder.environment().put("TEMP", root.toString());
            builder.environment().put("TMP", root.toString());
            broker = builder.start();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            Path marker = null;
            while (broker.isAlive() && System.nanoTime() - deadline < 0) {
                marker = holdingMarker(root);
                if (marker != null) break;
                Thread.sleep(25);
            }
            if (marker == null || !broker.isAlive())
                throw new AssertionError("Native hold fixture not ready");
            if (forcedCrash) {
                // CI-only synthetic destructive lifecycle test. The trusted broker
                // reported its exact child PID after validating job and token.
                // Do not kill or enumerate other processes. If Java cannot
                // observe that PID, fail BEFORE forcibly stopping the broker.
                if (Files.size(log) > 65536) throw new AssertionError("Unexpected test log size");
                String before = Files.readString(log);
                var matcher = java.util.regex.Pattern.compile("(?m)^Synthetic live probe PID=([0-9]+)\\s*$").matcher(before);
                if (!matcher.find()) throw new AssertionError("Native child PID unavailable");
                long pid = Long.parseLong(matcher.group(1));
                if (pid == broker.pid() || matcher.find())
                    throw new AssertionError("Unexpected native PID checkpoint");
                ProcessHandle child = ProcessHandle.of(pid)
                        .orElseThrow(() -> new AssertionError("Cannot observe exact synthetic child"));
                if (!child.isAlive() || !broker.isAlive())
                    throw new AssertionError("Expected live broker and child before forced exit");
                // Register observation before terminating only the broker we own.
                var exited = child.onExit();
                broker.destroyForcibly();
                if (!broker.waitFor(5, TimeUnit.SECONDS))
                    throw new AssertionError("Forced broker exit not observed");
                exited.get(5, TimeUnit.SECONDS);
                if (child.isAlive() || !Files.readString(marker).equals("holding"))
                    throw new AssertionError("Isolated child survived or completed normally");
                crashVerified = true;
                System.out.println("Forced broker exit: exact live synthetic child terminated; no normal completion");
                return;
            }
            // The broker verifies the exact native Job Object membership and the
            // live process handle at EOF. Java descendant snapshots are not
            // authoritative for AppContainer and nested jobs.
            broker.getOutputStream().close();
            if (!broker.waitFor(10, TimeUnit.SECONDS) || broker.exitValue() != 42)
                throw new AssertionError("Broker did not acknowledge cooperative cancellation");
            if (Files.size(log) > 65536) throw new AssertionError("Unexpected test log size");
            String evidence = Files.readString(log);
            System.out.print(evidence);
            if (!evidence.contains("Native cancellation: exact single live job member at pipe EOF, then handle signaled")
                    || !evidence.contains("Native child handle signaled after job close; exit code=")
                    || !evidence.contains("Live AppContainer child terminated on broker stdin EOF; native fixture removed")
                    || evidence.contains("cleanup failed") || evidence.contains("preserved after")
                    || evidence.contains("NOT VERIFIED"))
                throw new AssertionError("Native cancellation or profile cleanup not confirmed");
            try (var paths = Files.list(root)) {
                if (!paths.toList().equals(List.of(log))) throw new AssertionError("Native test directory residue");
            }
            clean = true;
            System.out.println("Java-to-native cancellation: exact job membership, native handle exit, native directory and profile cleanup call confirmed");
        } finally {
            if (broker != null && broker.isAlive()) {
                try { broker.getOutputStream().close(); } catch (java.io.IOException ignored) {}
                if (!broker.waitFor(5, TimeUnit.SECONDS)) {
                    broker.destroyForcibly();
                    broker.waitFor(5, TimeUnit.SECONDS);
                }
            }
            if (clean) {
                Files.delete(log);
                Files.delete(root);
            } else {
                // A forced broker exit cannot run its destructors. Preserve this
                // isolated CI fixture (including any OS profile residue), never
                // sweep user temp or app profiles. This is not a cleanup pass.
                if (crashVerified) System.out.println("Forced-exit residue deliberately preserved on disposable runner: " + root);
                else System.err.println("Native cancellation evidence preserved at " + root);
                if (Files.isRegularFile(log, LinkOption.NOFOLLOW_LINKS) && Files.size(log) <= 65536)
                    System.err.print(Files.readString(log));
            }
        }
    }
}
