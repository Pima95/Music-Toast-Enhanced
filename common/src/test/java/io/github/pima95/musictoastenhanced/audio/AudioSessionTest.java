// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.*;
import java.nio.file.*;
import java.util.Comparator;

public final class AudioSessionTest {
    private AudioSessionTest() {}

    public static void run() {
        Path root = null;
        try {
            root = Files.createTempDirectory("mte-session-test").toRealPath();
            var session = new AudioSession(root);
            Path directory = session.directory();
            // Many successfully consumed outputs must not exhaust the registry.
            for (int i = 0; i < 1100; i++) {
                Path path = session.create("mte-audio-", ".ogg");
                Files.delete(path);
            }
            Path owned = session.create("mte-input-", ".ogg");
            Path foreign = Files.writeString(directory.resolve("personal.txt"), "preserve");
            var other = new AudioSession(root);
            Path otherPath = other.create("mte-audio-", ".ogg");
            session.remove(otherPath);
            if (!Files.exists(otherPath)) throw new AssertionError("Another session changed");
            if (session.close() || Files.exists(owned) || !Files.readString(foreign).equals("preserve"))
                throw new AssertionError("Session cleanup ownership violated");
            if (!other.close() || Files.exists(otherPath)) throw new AssertionError("Normal session cleanup failed");
            // Exercise the same admission control using a tiny synthetic limit.
            var limited = new AudioSession(root, 1024);
            Path first = limited.create("mte-audio-", ".ogg");
            Path residue = limited.create("mte-input-", ".ogg");
            Files.write(first, new byte[600]);
            Files.write(residue, new byte[300]);
            limited.reserve(124, null, () -> false);
            try {
                limited.reserve(125, null, () -> false);
                throw new AssertionError("Aggregate session budget exceeded");
            } catch (IOException expected) {}
            Files.delete(first); // a consumer may delete an output directly
            limited.reserve(724, null, () -> false);
            try {
                limited.reserve(725, null, () -> false);
                throw new AssertionError("Residual input was not counted");
            } catch (IOException expected) {}
            if (!limited.close()) throw new AssertionError("Limited session cleanup failed");
            System.out.println("Aggregate audio session admission limit and residual accounting passed");
            testAdmissionScan(root);
            // Pre-cancel and expired deadline reject before opening any media or launching a decoder.
            var missing = new io.github.pima95.musictoastenhanced.music.LocalTrackLibrary.Source(root.resolve("missing.ogg"), null);
            try {
                JavaAudioDecoder.convert(missing, root, () -> true);
                throw new AssertionError("Cancelled conversion accepted");
            } catch (InterruptedIOException expected) {}
            try {
                JavaAudioDecoder.convert(missing, root, System.nanoTime() - 1);
                throw new AssertionError("Expired conversion accepted");
            } catch (JavaAudioDecoder.ConversionTimeoutException expected) {}
            System.out.println("Audio session ownership, bounded registry and conversion cancellation checks passed");
        } catch (IOException e) { throw new AssertionError(e); }
        finally {
            if (root != null) try (var files = Files.walk(root)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            } catch (IOException e) { throw new AssertionError(e); }
        }
    }

    private static void testAdmissionScan(Path root) throws IOException {
        var session = new AudioSession(root, 64);
        for (int i = 0; i < 32; i++) Files.write(session.create("cached-", ".ogg"), new byte[1]);
        Path last = Files.write(session.create("pending-", ".ogg"), new byte[8]);
        var checks = new java.util.concurrent.atomic.AtomicInteger();
        try {
            session.reserve(24, null, () -> checks.incrementAndGet() == 2);
            throw new AssertionError("Cancelled admission scan accepted");
        } catch (InterruptedIOException expected) {}
        try {
            session.reserve(24, System.nanoTime() - 1, () -> false);
            throw new AssertionError("Expired admission scan accepted");
        } catch (JavaAudioDecoder.ConversionTimeoutException expected) {}
        // Simulate a consumer removing a later entry while accounting is underway.
        session.reserve(32, null, () -> {
            try { Files.deleteIfExists(last); }
            catch (IOException e) { throw new UncheckedIOException(e); }
            return false;
        });
        session.reserve(32, null, () -> false);
        try {
            session.reserve(33, null, () -> false);
            throw new AssertionError("Scan lost surviving entries");
        } catch (IOException expected) {}
        Path replaced = session.create("changed-", ".ogg");
        Files.delete(replaced);
        Files.createDirectory(replaced);
        try {
            session.reserve(0, null, () -> false);
            throw new AssertionError("Unexpected directory ignored during admission");
        } catch (IOException expected) {}
        if (session.close() || !Files.isDirectory(replaced))
            throw new AssertionError("Unexpected directory not preserved");
        Files.delete(replaced);
        if (!session.close()) throw new AssertionError("Admission recovery cleanup failed");
        System.out.println("Audio admission scan cancellation, deadline, concurrent deletion and type checks passed");
    }
}
