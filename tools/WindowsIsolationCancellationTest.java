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
        if (args.length != 1 || !System.getProperty("os.name").toLowerCase(java.util.Locale.ROOT).contains("win"))
            throw new AssertionError("Windows cancellation test requires trusted native helper");
        Path helper = Path.of(args[0]).toRealPath();
        if (!Files.isRegularFile(helper, LinkOption.NOFOLLOW_LINKS)) throw new AssertionError("Helper missing");
        Path root = Files.createTempDirectory("mte-native-cancel-test-").toRealPath();
        Path log = root.resolve("broker.log");
        Process broker = null;
        List<ProcessHandle> children = List.of();
        boolean clean = false;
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
            // AppContainer processes may be omitted by the Java/OS snapshot.
            // The marker proves the child reached the hold branch; the broker
            // owns its native process handle and verifies termination directly.
            try {
                children = broker.descendants().filter(ProcessHandle::isAlive).toList();
            } catch (SecurityException unavailable) {
                System.out.println("Java descendant enumeration unavailable");
            }
            if (children.size() > 1) throw new AssertionError("Unexpected additional live child");
            if (children.isEmpty())
                System.out.println("Java did not enumerate isolated child; require native handle evidence");
            broker.getOutputStream().close();
            if (!broker.waitFor(10, TimeUnit.SECONDS) || broker.exitValue() != 42)
                throw new AssertionError("Broker did not acknowledge cooperative cancellation");
            if (children.stream().anyMatch(ProcessHandle::isAlive))
                throw new AssertionError("Isolated child remains alive");
            if (Files.size(log) > 65536) throw new AssertionError("Unexpected test log size");
            String evidence = Files.readString(log);
            System.out.print(evidence);
            if (!evidence.contains("Native child handle signaled after job close; exit code=")
                    || !evidence.contains("Live AppContainer child terminated on broker stdin EOF; native fixture removed")
                    || evidence.contains("cleanup failed") || evidence.contains("preserved after")
                    || evidence.contains("NOT VERIFIED"))
                throw new AssertionError("Native cancellation or profile cleanup not confirmed");
            try (var paths = Files.list(root)) {
                if (!paths.toList().equals(List.of(log))) throw new AssertionError("Native test directory residue");
            }
            clean = true;
            System.out.println("Java-to-native cancellation: native handle exit, native directory cleanup and profile cleanup call confirmed");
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
                // Preserve unfamiliar residue on failure rather than recursively deleting.
                System.err.println("Native cancellation evidence preserved at " + root);
                if (Files.isRegularFile(log, LinkOption.NOFOLLOW_LINKS) && Files.size(log) <= 65536)
                    System.err.print(Files.readString(log));
            }
        }
    }
}
