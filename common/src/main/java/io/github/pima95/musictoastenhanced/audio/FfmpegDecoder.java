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
        return convert(source, gameDirectory, false);
    }

    /** Compatibility fallback: bounded, stereo signed 16-bit PCM, no original media in JVM. */
    public static Path convertPcm(LocalTrackLibrary.Source source, Path gameDirectory) throws IOException {
        return convert(source, gameDirectory, true);
    }

    private static synchronized Path convert(LocalTrackLibrary.Source source, Path gameDirectory, boolean pcm) throws IOException {
        long outputLimit = pcm ? LIMIT : 128L * 1024 * 1024;
        Path input = null, output = null;
        Process process = null;
        boolean success = false;
        try {
            String format = format(source.extension());
            // Copy via bounded, checked Source.open; no untrusted filenames passed to the CLI.
            input = Files.createTempFile("mte-input-", "." + source.extension());
            try (var in = source.open(); var out = Files.newOutputStream(input)) {
                byte[] buf = new byte[65536];
                long total = 0;
                for (int n; (n = in.read(buf)) >= 0;) {
                    if (Thread.currentThread().isInterrupted()) throw new IOException("Media preparation interrupted");
                    total += n;
                    if (total > LIMIT) throw new IOException("Media exceeds 256 MiB");
                    out.write(buf, 0, n);
                }
            }
            output = Files.createTempFile("mte-audio-", pcm ? ".wav" : ".ogg");
            // No shell, no network protocols, only first audio stream, no video output.
            String executable = executable(gameDirectory);
            boolean bundled = BundledFfmpeg.owns(executable);
            var command = new java.util.ArrayList<>(java.util.List.of(executable, "-nostdin", "-loglevel", "error", "-y",
                    "-max_alloc", "67108864", "-hwaccel", "none", "-threads", "1",
                    "-probesize", "8388608", "-analyzeduration", "10000000",
                    "-protocol_whitelist", "file", "-format_whitelist", format, "-f", format));
            if (format.equals("mov")) command.addAll(java.util.List.of("-enable_drefs", "0", "-use_absolute_path", "0"));
            command.addAll(java.util.List.of("-i", input.toAbsolutePath().toString(),
                    "-map", "0:a:0", "-vn", "-sn", "-dn", "-map_metadata", "-1", "-map_chapters", "-1",
                    "-ac", "2", "-ar", "44100", "-t", "7201"));
            if (pcm) command.addAll(java.util.List.of("-c:a", "pcm_s16le", "-threads", "1", "-f", "wav"));
            else command.addAll(java.util.List.of("-c:a", bundled ? "vorbis" : "libvorbis",
                    "-strict", bundled ? "-2" : "normal", "-q:a", "5", "-threads", "1", "-f", "ogg"));
            command.addAll(java.util.List.of("-fs", Long.toString(outputLimit), output.toAbsolutePath().toString()));
            ProcessBuilder builder = new ProcessBuilder(command)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.PIPE);
            BundledFfmpeg.configure(builder, executable);
            process = builder.start();
            Process running = process;
            var diagnosticLimit = new java.util.concurrent.atomic.AtomicBoolean();
            var diagnosticReader = new java.util.concurrent.FutureTask<byte[]>(() -> {
                try (var in = running.getErrorStream()) {
                    byte[] data = in.readNBytes(65537);
                    if (data.length > 65536) diagnosticLimit.set(true);
                    return data;
                }
            });
            Thread reader = new Thread(diagnosticReader, "Music Toast decoder diagnostics");
            reader.setDaemon(true);
            reader.start();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
            while (!process.waitFor(200, TimeUnit.MILLISECONDS)) {
                if (System.nanoTime() - deadline >= 0 || diagnosticLimit.get())
                    throw new IOException("FFmpeg time or diagnostic size limit exceeded");
                if (!Files.isRegularFile(output, LinkOption.NOFOLLOW_LINKS) || Files.size(output) >= outputLimit)
                    throw new IOException("FFmpeg output size or file type limit exceeded");
            }
            byte[] diagnosticBytes;
            try { diagnosticBytes = diagnosticReader.get(5, TimeUnit.SECONDS); }
            catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
                throw new IOException("Decoder diagnostics unavailable", e);
            }
            if (diagnosticBytes.length > 65536) throw new IOException("Decoder diagnostic size limit exceeded");
            if (process.exitValue() != 0 || Files.size(output) <= 44 || Files.size(output) >= outputLimit - 65536) {
                String detail = new String(diagnosticBytes, 0, Math.min(4096, diagnosticBytes.length),
                        java.nio.charset.StandardCharsets.UTF_8).replaceAll("[\\p{Cntrl}\\p{Cf}]", " ").strip();
                throw new IOException("FFmpeg exit " + process.exitValue() + ": "
                        + (detail.isBlank() ? "No usable audio stream or output limit exceeded" : detail));
            }
            if (pcm) {
                try (var in = new BufferedInputStream(Files.newInputStream(output));
                     var audio = javax.sound.sampled.AudioSystem.getAudioInputStream(in)) {
                    var af = audio.getFormat();
                    double duration = audio.getFrameLength() / (double)af.getFrameRate();
                    if (!javax.sound.sampled.AudioFormat.Encoding.PCM_SIGNED.equals(af.getEncoding())
                            || af.getChannels() != 2 || af.getSampleSizeInBits() != 16
                            || af.getSampleRate() != 44100 || af.getFrameSize() != 4 || af.isBigEndian()
                            || !Double.isFinite(duration) || duration <= 0 || duration > 7200)
                        throw new IOException("Invalid PCM fallback format");
                    if (audio.readNBytes(4096).length < 4) throw new IOException("Empty PCM fallback");
                } catch (javax.sound.sampled.UnsupportedAudioFileException e) {
                    throw new IOException("Invalid PCM fallback container", e);
                }
            } else try (var in = new BufferedInputStream(Files.newInputStream(output))) {
                double duration = OggVorbisDuration.read(in);
                if (!Double.isFinite(duration) || duration <= 0 || duration > 7200)
                    throw new IOException("Invalid or oversized decoded audio");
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
                // Best-effort termination only; not a sandbox or OS-enforced process-tree limit.
                boolean interrupted = Thread.interrupted();
                try {
                    process.descendants().forEach(child -> {
                        try { child.destroyForcibly(); } catch (RuntimeException ignored) { }
                    });
                    process.destroyForcibly();
                    process.waitFor(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) { interrupted = true; }
                finally { if (interrupted) Thread.currentThread().interrupt(); }
            }
            cleanup(input);
            if (!success) cleanup(output);
        }
    }

    private static void cleanup(Path path) {
        if (path == null) return;
        for (int attempt = 0; attempt < 4; attempt++) {
            try { Files.deleteIfExists(path); return; }
            catch (IOException e) {
                try { Thread.sleep(50L * (attempt + 1)); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); break; }
            }
        }
        // A transient Windows file lock must not mask conversion success/failure.
        path.toFile().deleteOnExit();
    }

    public static String format(String extension) throws IOException {
        return switch (extension) {
            case "ogg", "oga", "opus" -> "ogg";
            case "mp3" -> "mp3";
            case "wav" -> "wav";
            case "mp4", "mov", "m4a" -> "mov";
            case "aac" -> "aac";
            case "flac" -> "flac";
            case "aiff", "aif" -> "aiff";
            case "wma" -> "asf";
            case "webm", "mka" -> "matroska";
            default -> throw new IOException("Unsupported input format");
        };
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
