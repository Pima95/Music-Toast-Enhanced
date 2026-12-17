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
            limited.reserve(124);
            try {
                limited.reserve(125);
                throw new AssertionError("Aggregate session budget exceeded");
            } catch (IOException expected) {}
            Files.delete(first); // a consumer may delete an output directly
            limited.reserve(724);
            try {
                limited.reserve(725);
                throw new AssertionError("Residual input was not counted");
            } catch (IOException expected) {}
            if (!limited.close()) throw new AssertionError("Limited session cleanup failed");
            System.out.println("Aggregate audio session admission limit and residual accounting passed");
            // Pre-cancel and expired deadline reject before opening any media or launching a decoder.
            var missing = new io.github.pima95.musictoastenhanced.music.LocalTrackLibrary.Source(root.resolve("missing.ogg"), null);
            try {
                FfmpegDecoder.convert(missing, root, () -> true);
                throw new AssertionError("Cancelled conversion accepted");
            } catch (InterruptedIOException expected) {}
            try {
                FfmpegDecoder.convert(missing, root, System.nanoTime() - 1);
                throw new AssertionError("Expired conversion accepted");
            } catch (FfmpegDecoder.ConversionTimeoutException expected) {}
            System.out.println("Audio session ownership, bounded registry and conversion cancellation checks passed");
        } catch (IOException e) { throw new AssertionError(e); }
        finally {
            if (root != null) try (var files = Files.walk(root)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            } catch (IOException e) { throw new AssertionError(e); }
        }
    }
}
