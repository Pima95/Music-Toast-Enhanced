// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.*;
import java.nio.file.*;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import io.github.pima95.musictoastenhanced.music.LocalTrackLibrary;

/** External, CPU-only converter; independently testable without Minecraft or native OpenAL. */
public final class FfmpegDecoder {
    private static final long LIMIT = 256L * 1024 * 1024;
    private FfmpegDecoder() {}

    public static Path convert(LocalTrackLibrary.Source source, Path gameDirectory) throws IOException {
        Path input = null, output = null, diagnostics = null;
        Process process = null;
        boolean success = false;
        try {
            if (source.entry() == null) {
                if (!Files.isRegularFile(source.path(), LinkOption.NOFOLLOW_LINKS)) throw new IOException("Missing media file");
                input = source.path();
            } else {
                input = Files.createTempFile("mte-input-", "." + source.extension());
                try (var in = source.open(); var out = Files.newOutputStream(input)) {
                    byte[] buf = new byte[65536];
                    long total = 0;
                    for (int n; (n = in.read(buf)) >= 0;) {
                        total += n;
                        if (total > LIMIT) throw new IOException("Archive audio exceeds 256 MiB");
                        out.write(buf, 0, n);
                    }
                }
            }
            output = Files.createTempFile("mte-audio-", ".ogg");
            // No shell, no network protocols, only first audio stream, no video output.
            String executable = executable(gameDirectory);
            diagnostics = Files.createTempFile("mte-ffmpeg-", ".log");
            boolean bundled = BundledFfmpeg.owns(executable);
            ProcessBuilder builder = new ProcessBuilder(executable, "-nostdin", "-loglevel", "error", "-y",
                    "-hwaccel", "none", "-threads", "1",
                    "-protocol_whitelist", "file,pipe", "-i", input.toAbsolutePath().toString(),
                    "-map", "0:a:0", "-vn", "-sn", "-dn", "-ac", "2", "-ar", "44100",
                    "-c:a", bundled ? "vorbis" : "libvorbis", "-strict", bundled ? "-2" : "normal",
                    "-q:a", "5", "-threads", "1", "-f", "ogg",
                    "-fs", Long.toString(LIMIT), output.toAbsolutePath().toString())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(diagnostics.toFile());
            BundledFfmpeg.configure(builder, executable);
            process = builder.start();
            if (!process.waitFor(120, TimeUnit.SECONDS)) throw new IOException("FFmpeg conversion timed out");
            if (process.exitValue() != 0 || Files.size(output) <= 44 || Files.size(output) >= LIMIT - 65536) {
                String detail;
                try (var in = Files.newInputStream(diagnostics)) {
                    detail = new String(in.readNBytes(4096), java.nio.charset.StandardCharsets.UTF_8)
                            .replaceAll("[\\r\\n]+", " ").strip();
                }
                throw new IOException("FFmpeg exit " + process.exitValue() + ": "
                        + (detail.isBlank() ? "No usable audio stream or output limit exceeded" : detail));
            }
            output.toFile().deleteOnExit();
            success = true;
            return output;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Media preparation interrupted", e);
        } catch (IOException e) {
            throw new IOException("Cannot decode " + source.name() + ": " + e.getMessage()
                    + " (media decoder failure)", e);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
                try { process.waitFor(5, TimeUnit.SECONDS); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            if (source.entry() != null && input != null) Files.deleteIfExists(input);
            if (!success && output != null) Files.deleteIfExists(output);
            if (diagnostics != null) Files.deleteIfExists(diagnostics);
        }
    }

    public static String executable(Path gameDirectory) throws IOException {
        if (Boolean.getBoolean("musictoastenhanced.requireBundled")) {
            Path bundled = BundledFfmpeg.resolve();
            if (bundled == null) throw new IOException("Packaged decoder missing for " + BundledFfmpeg.platform());
            return bundled.toString();
        }
        String explicit = System.getProperty("musictoastenhanced.ffmpeg");
        if (explicit != null && !explicit.isBlank()) {
            Path configured;
            try { configured = Path.of(explicit).toAbsolutePath().normalize(); }
            catch (InvalidPathException e) { throw new IOException("Invalid FFmpeg JVM override", e); }
            if (!Files.isRegularFile(configured)) throw new IOException("Configured FFmpeg not found: " + configured);
            return configured.toString();
        }
        Path bundled = BundledFfmpeg.resolve();
        if (bundled != null) return bundled.toString();
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        String name = windows ? "ffmpeg.exe" : "ffmpeg";
        // Optional portable copy, never downloaded or executed from tracks/ZIP contents.
        Path tools = gameDirectory.toAbsolutePath().normalize().resolve("tools").resolve(name);
        if (Files.isRegularFile(tools)) return tools.toString();
        if (windows) {
            String local = System.getenv("LOCALAPPDATA");
            if (local != null) {
                Path link = Path.of(local, "Microsoft", "WinGet", "Links", name);
                if (Files.isRegularFile(link)) return link.toString();
                Path packages = Path.of(local, "Microsoft", "WinGet", "Packages");
                if (Files.isDirectory(packages)) try (var dirs = Files.list(packages)) {
                    for (Path dir : dirs.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT)
                            .startsWith("gyan.ffmpeg")).sorted().toList()) {
                        try (var files = Files.find(dir, 5, (p, attrs) -> attrs.isRegularFile()
                                && p.getFileName().toString().equalsIgnoreCase(name))) {
                            var executable = files.findFirst();
                            if (executable.isPresent()) return executable.get().toString();
                        }
                    }
                } catch (IOException | SecurityException ignored) { }
            }
        }
        // Resolve an absolute executable from PATH. On Windows this also avoids
        // accidentally running a same-named executable from the current directory.
        String env = System.getenv("PATH");
        if (env != null) for (String part : env.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
            if (part.isBlank()) continue;
            try {
                Path candidate = Path.of(part.replace("\"", "")).resolve(name).toAbsolutePath().normalize();
                if (Files.isRegularFile(candidate) && (windows || Files.isExecutable(candidate)))
                    return candidate.toString();
            } catch (InvalidPathException | SecurityException ignored) { }
        }
        throw new IOException("No compatible packaged decoder. Optional external FFmpeg path: "
                + gameDirectory.toAbsolutePath().normalize().resolve("tools").resolve(name));
    }

}
