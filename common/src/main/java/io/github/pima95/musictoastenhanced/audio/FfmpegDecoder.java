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
    private static Path session;
    private static final Object PROCESS_LOCK = new Object();
    private static Process activeProcess;
    private static boolean shuttingDown;
    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            Process running;
            synchronized (PROCESS_LOCK) {
                shuttingDown = true;
                running = activeProcess;
            }
            stopProcess(running);
        }, "Music Toast decoder shutdown"));
    }
    private FfmpegDecoder() {}

    // One new private directory per JVM, never reuse or sweep someone else's temp files.
    private static Path sessionDirectory() throws IOException {
        if (session == null) {
            session = Files.createTempDirectory("mte-audio-session-");
            session.toFile().deleteOnExit();
        }
        if (!Files.isDirectory(session, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Audio session directory unavailable");
        return session;
    }

    private static Process startManaged(ProcessBuilder builder) throws IOException {
        synchronized (PROCESS_LOCK) {
            if (shuttingDown) throw new IOException("Audio decoder is shutting down");
            if (activeProcess != null && activeProcess.isAlive())
                throw new IOException("Previous decoder process has not exited");
            activeProcess = builder.start();
            return activeProcess;
        }
    }

    private static void stopProcess(Process process) {
        if (process == null || !process.isAlive()) return;
        // Best effort, not a kernel-enforced process-tree boundary.
        boolean interrupted = Thread.interrupted();
        try {
            try {
                process.descendants().forEach(child -> {
                    try { child.destroyForcibly(); } catch (RuntimeException ignored) { }
                });
            } catch (RuntimeException ignored) { }
            process.destroyForcibly();
            process.waitFor(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) { interrupted = true; }
        catch (RuntimeException ignored) { }
        finally { if (interrupted) Thread.currentThread().interrupt(); }
    }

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
            Path workspace = sessionDirectory();
            input = Files.createTempFile(workspace, "mte-input-", "." + source.extension());
            input.toFile().deleteOnExit();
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
            output = Files.createTempFile(workspace, "mte-audio-", pcm ? ".wav" : ".ogg");
            output.toFile().deleteOnExit();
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
            BundledFfmpeg.configure(builder, executable, workspace);
            process = startManaged(builder);
            process.getOutputStream().close();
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
            if (process.exitValue() != 0 || !Files.isRegularFile(output, LinkOption.NOFOLLOW_LINKS)
                    || Files.size(output) <= 44 || Files.size(output) >= outputLimit - 65536) {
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
            stopProcess(process);
            synchronized (PROCESS_LOCK) {
                if (activeProcess == process && (process == null || !process.isAlive())) activeProcess = null;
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
            try {
                configured = Path.of(explicit);
                if (!configured.isAbsolute()) throw new IOException("Configured FFmpeg must use an absolute path");
                configured = configured.toRealPath();
            } catch (InvalidPathException e) { throw new IOException("Invalid FFmpeg JVM override", e); }
            boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
            if (!Files.isRegularFile(configured, LinkOption.NOFOLLOW_LINKS)
                    || (!windows && !Files.isExecutable(configured)))
                throw new IOException("Configured FFmpeg is not an executable file");
            return configured.toString();
        }
        Path bundled = BundledFfmpeg.resolve();
        if (bundled != null) return bundled.toString();
        // Fail closed. A missing package must not cause an unexpected executable
        // from the instance tools directory, WinGet or PATH to run automatically.
        throw new IOException("No compatible packaged decoder; an explicitly trusted absolute FFmpeg path is required");
    }
}
