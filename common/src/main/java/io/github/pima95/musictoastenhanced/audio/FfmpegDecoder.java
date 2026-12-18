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
    private static AudioSession session;
    private static final java.util.concurrent.locks.ReentrantLock CONVERSION = new java.util.concurrent.locks.ReentrantLock(true);
    private static final Object PROCESS_LOCK = new Object();
    private static Process activeProcess;
    private static volatile Process cooperativeProcess;
    private static volatile boolean shuttingDown;
    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            Process running;
            synchronized (PROCESS_LOCK) {
                shuttingDown = true;
                running = activeProcess;
            }
            stopProcess(running);
            try {
                if (CONVERSION.tryLock(5, TimeUnit.SECONDS)) {
                    try {
                        // Do not remove files if a decoder may still be using them.
                        synchronized (PROCESS_LOCK) {
                            if (activeProcess != null && activeProcess.isAlive()) return;
                        }
                        if (session != null && !session.close())
                            System.getLogger("musictoastenhanced").log(System.Logger.Level.WARNING,
                                    "Audio session cleanup incomplete; residual files preserved");
                    } finally { CONVERSION.unlock(); }
                }
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "Music Toast decoder shutdown"));
    }
    private FfmpegDecoder() {}

    // One new private directory per JVM, never reuse or sweep someone else's temp files.
    private static Path sessionDirectory() throws IOException {
        // A previous decoder which could not be stopped must not overlap a
        // new snapshot or conversion, including temporary-space accounting.
        synchronized (PROCESS_LOCK) {
            if (activeProcess != null && activeProcess.isAlive())
                throw new IOException("Previous decoder process has not exited");
        }
        if (session == null) session = new AudioSession(Path.of(System.getProperty("java.io.tmpdir")));
        return session.directory();
    }

    public static final class ConversionTimeoutException extends IOException {
        ConversionTimeoutException() { super("Media conversion deadline exceeded"); }
    }

    public static final class DecoderExitException extends IOException {
        private DecoderExitException(String diagnostic) { super(diagnostic); }
    }

    /** Return only our bounded, constructed status, never a raw exception or path. */
    public static String exitDiagnostic(Throwable failure) {
        Throwable cause = failure;
        for (int depth = 0; cause != null && depth < 8; depth++, cause = cause.getCause()) {
            if (cause instanceof DecoderExitException) return cause.getMessage();
        }
        return "decoder or output validation failed";
    }

    static void checkRequest(Long deadline, java.util.function.BooleanSupplier cancelled) throws IOException {
        if (shuttingDown || Thread.currentThread().isInterrupted() || cancelled.getAsBoolean())
            throw new InterruptedIOException("Media preparation cancelled");
        if (deadline != null && System.nanoTime() - deadline >= 0)
            throw new ConversionTimeoutException();
    }

    private static Process startManaged(ProcessBuilder builder, boolean cooperative) throws IOException {
        synchronized (PROCESS_LOCK) {
            if (shuttingDown) throw new IOException("Audio decoder is shutting down");
            if (activeProcess != null && activeProcess.isAlive())
                throw new IOException("Previous decoder process has not exited");
            activeProcess = builder.start();
            cooperativeProcess = cooperative ? activeProcess : null;
            return activeProcess;
        }
    }

    private static void stopProcess(Process process) {
        if (process == null || !process.isAlive()) return;
        // Best effort, not a kernel-enforced process-tree boundary.
        boolean interrupted = Thread.interrupted();
        try {
            if (process == cooperativeProcess) {
                // EOF on the private broker stdin signals cancellation. FFmpeg itself
                // has NUL stdin. Give the broker time to close its job and clean up.
                try { process.getOutputStream().close(); } catch (IOException ignored) { }
                try {
                    if (process.waitFor(3, TimeUnit.SECONDS)) return;
                } catch (InterruptedException e) {
                    // A second interrupt during cooperative shutdown must not
                    // skip the forced termination path.
                    interrupted = true;
                }
            }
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

    /** Byte-preserving session snapshot, without launching a decoder. */
    public static NativeAudioFormat.Snapshot snapshotNative(LocalTrackLibrary.Source source,
                                     java.util.function.BooleanSupplier cancelled) throws IOException {
        String ext = source.extension();
        if (!NativeAudioFormat.supports(ext)) return null;
        boolean locked = false, success = false;
        Path path = null;
        try {
            checkRequest(null, cancelled);
            while (!(locked = CONVERSION.tryLock(100, TimeUnit.MILLISECONDS))) checkRequest(null, cancelled);
            checkRequest(null, cancelled);
            sessionDirectory();
            long total = 0, limit = NativeAudioFormat.limit(ext);
            session.reserve(limit, null, cancelled);
            path = session.create("mte-native-", "." + ext);
            try (var in = source.open(); var out = Files.newOutputStream(path)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) != -1;) {
                    checkRequest(null, cancelled);
                    if (n == 0 || n > limit - total) throw new IOException("Native media size or read limit");
                    total += n;
                    out.write(buffer, 0, n);
                }
            }
            var snapshot = NativeAudioFormat.inspect(path, ext, cancelled);
            checkRequest(null, cancelled);
            success = true;
            return snapshot;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Native audio preparation interrupted");
        } finally {
            if (locked) {
                try { if (!success) cleanup(path); }
                finally { CONVERSION.unlock(); }
            }
        }
    }

    public static Path convert(LocalTrackLibrary.Source source, Path gameDirectory) throws IOException {
        return convert(source, gameDirectory, null, () -> false);
    }

    public static Path convert(LocalTrackLibrary.Source source, Path gameDirectory, long deadline) throws IOException {
        return convert(source, gameDirectory, deadline, () -> false);
    }

    public static Path convert(LocalTrackLibrary.Source source, Path gameDirectory,
                               java.util.function.BooleanSupplier cancelled) throws IOException {
        return convert(source, gameDirectory, null, cancelled);
    }

    /** Alias for the sole normalized output: bounded stereo signed 16-bit PCM. */
    public static Path convertPcm(LocalTrackLibrary.Source source, Path gameDirectory) throws IOException {
        return convert(source, gameDirectory);
    }

    public static Path convertPcm(LocalTrackLibrary.Source source, Path gameDirectory,
                                  java.util.function.BooleanSupplier cancelled) throws IOException {
        return convert(source, gameDirectory, cancelled);
    }

    private static Path convert(LocalTrackLibrary.Source source, Path gameDirectory,
                                Long deadline, java.util.function.BooleanSupplier cancelled) throws IOException {
        // Waiting for another conversion must also honor cancellation and the import deadline.
        boolean locked = false;
        try {
            checkRequest(deadline, cancelled);
            while (!(locked = CONVERSION.tryLock(100, TimeUnit.MILLISECONDS)))
                checkRequest(deadline, cancelled);
            checkRequest(deadline, cancelled);
            return convertLocked(source, gameDirectory, deadline, cancelled);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Media preparation interrupted");
        } finally { if (locked) CONVERSION.unlock(); }
    }

    private static Path convertLocked(LocalTrackLibrary.Source source, Path gameDirectory,
                                      Long requestDeadline, java.util.function.BooleanSupplier cancelled) throws IOException {
        long outputLimit = LIMIT;
        Path input = null, output = null;
        Process process = null;
        boolean success = false;
        try {
            String format = format(source.extension());
            // Copy via bounded, checked Source.open; no untrusted filenames passed to the CLI.
            Path workspace = sessionDirectory();
            session.reserve(LIMIT + outputLimit, requestDeadline, cancelled);
            input = session.create("mte-input-", "." + source.extension());
            try (var in = source.open(); var out = Files.newOutputStream(input)) {
                byte[] buf = new byte[65536];
                long total = 0;
                for (int n; (n = in.read(buf)) >= 0;) {
                    checkRequest(requestDeadline, cancelled);
                    total += n;
                    if (total > LIMIT) throw new IOException("Media exceeds 256 MiB");
                    out.write(buf, 0, n);
                }
            }
            checkRequest(requestDeadline, cancelled);
            output = session.create("mte-audio-", ".wav");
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
            // Never request FFmpeg's experimental Vorbis encoder.
            command.addAll(java.util.List.of("-c:a", "pcm_s16le", "-threads", "1", "-fflags", "+bitexact", "-f", "wav"));
            command.addAll(java.util.List.of("-fs", Long.toString(outputLimit), output.toAbsolutePath().toString()));
            boolean isolated = DecoderIsolation.required();
            if (isolated && !bundled) throw new IOException("Isolation requires the packaged decoder");
            boolean windowsIsolation = isolated && DecoderIsolation.windowsMode();
            var launch = windowsIsolation ? DecoderIsolation.wrapWindows(executable, input, output, format)
                    : isolated ? DecoderIsolation.wrap(command, input, output) : command;
            ProcessBuilder builder = new ProcessBuilder(launch)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.PIPE);
            BundledFfmpeg.configure(builder, isolated ? launch.getFirst() : executable, workspace);
            if (isolated) {
                // Do not feed decoder library search paths to the sandbox launcher itself.
                builder.environment().remove("LD_LIBRARY_PATH");
            }
            if (windowsIsolation) DecoderIsolation.configureWindowsHelper(builder);
            checkRequest(requestDeadline, cancelled);
            process = startManaged(builder, windowsIsolation);
            if (!windowsIsolation) process.getOutputStream().close();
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
                checkRequest(requestDeadline, cancelled);
                if (System.nanoTime() - deadline >= 0 || diagnosticLimit.get())
                    throw new IOException("FFmpeg time or diagnostic size limit exceeded");
                if (!Files.isRegularFile(output, LinkOption.NOFOLLOW_LINKS) || Files.size(output) >= outputLimit)
                    throw new IOException("FFmpeg output size or file type limit exceeded");
            }
            checkRequest(requestDeadline, cancelled);
            byte[] diagnosticBytes;
            try { diagnosticBytes = diagnosticReader.get(5, TimeUnit.SECONDS); }
            catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
                throw new IOException("Decoder diagnostics unavailable", e);
            }
            if (diagnosticBytes.length > 65536) throw new IOException("Decoder diagnostic size limit exceeded");
            if (process.exitValue() != 0) {
                String diagnostic = DecoderDiagnostics.describe(process.exitValue(), windowsIsolation, diagnosticBytes);
                System.getLogger("musictoastenhanced").log(System.Logger.Level.WARNING,
                        "Audio decoder failed: format=" + format + ", output=PCM, " + diagnostic);
                throw new DecoderExitException(diagnostic);
            }
            if (!Files.isRegularFile(output, LinkOption.NOFOLLOW_LINKS)
                    || Files.size(output) <= 44 || Files.size(output) >= outputLimit - 65536) {
                System.getLogger("musictoastenhanced").log(System.Logger.Level.WARNING,
                        "Audio decoder rejected PCM: empty, invalid or size limit; format=" + format);
                throw new IOException("PCM output empty, invalid or size limit exceeded");
            }
            // Validate the container before publication or JVM audio parsing.
            try {
                NativeAudioFormat.validateDecoded(output, true, requestDeadline, cancelled);
            } catch (ConversionTimeoutException | InterruptedIOException e) {
                throw e;
            } catch (IOException e) {
                System.getLogger("musictoastenhanced").log(System.Logger.Level.WARNING,
                        "Audio decoder rejected malformed PCM output; format=" + format);
                throw new IOException("Invalid normalized PCM output", e);
            }
            checkRequest(requestDeadline, cancelled);
            success = true;
            return output;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            var failure = new InterruptedIOException("Media preparation interrupted");
            failure.initCause(e);
            throw failure;
        } catch (ConversionTimeoutException | InterruptedIOException e) {
            throw e;
        } catch (IOException e) {
            throw new IOException("Cannot decode " + source.name() + ": " + e.getMessage()
                    + " (media decoder failure)", e);
        } finally {
            stopProcess(process);
            synchronized (PROCESS_LOCK) {
                if (activeProcess == process && (process == null || !process.isAlive())) {
                    activeProcess = null;
                    cooperativeProcess = null;
                }
            }
            if (process == null || !process.isAlive()) {
                cleanup(input);
                if (!success) cleanup(output);
            }
        }
    }

    private static void cleanup(Path path) {
        if (path == null) return;
        for (int attempt = 0; attempt < 4; attempt++) {
            try { if (session != null) session.remove(path); return; }
            catch (IOException e) {
                try { Thread.sleep(50L * (attempt + 1)); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); break; }
            }
        }
        // A transient Windows file lock must not mask conversion success/failure.
        // Keep the path in the bounded current-session registry for orderly shutdown.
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
