// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import java.util.Locale;
import javax.sound.sampled.*;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import io.github.pima95.musictoastenhanced.music.LocalTrackLibrary;

/** Native Vorbis or Java Sound PCM, with optional local FFmpeg for other codecs. */
public final class LocalAudio {
    private static final long LIMIT = 256L * 1024 * 1024;
    private LocalAudio() {}

    public record Prepared(LocalTrackLibrary.Source source, Path converted, boolean vorbis, double duration) {
        private InputStream input() throws IOException {
            return new BufferedInputStream(converted == null ? source.open() : Files.newInputStream(converted));
        }
        public AudioStream open() throws IOException {
            InputStream in = input();
            try {
                return vorbis ? new JOrbisAudioStream(in) : new Pcm(in);
            } catch (IOException | RuntimeException e) {
                in.close();
                throw e;
            }
        }
        public void discard() {
            if (converted != null) try { Files.deleteIfExists(converted); } catch (IOException ignored) { }
        }
    }

    public static Prepared prepare(LocalTrackLibrary.Source source, Path gameDirectory) throws IOException {
        if (source.extension().equals("ogg") || source.extension().equals("oga")) {
            try {
                double duration;
                try (var in = new BufferedInputStream(source.open())) { duration = OggVorbisDuration.read(in); }
                var result = new Prepared(source, null, true, duration);
                try (var stream = result.open()) {
                    if (stream.getFormat().getChannels() > 2 || stream.getFormat().getChannels() < 1)
                        throw new IOException("Unsupported Vorbis channel count");
                    var data = stream.read(4096);
                    if (data == null || !data.hasRemaining()) throw new IOException("Empty audio");
                }
                return result;
            } catch (IOException | RuntimeException ignored) { }
        }
        try {
            return pcm(source, null);
        } catch (IOException | RuntimeException ignored) {
            Path converted = convert(source, gameDirectory);
            try {
                double duration;
                try (var in = new BufferedInputStream(Files.newInputStream(converted))) {
                    duration = OggVorbisDuration.read(in);
                }
                var result = new Prepared(source, converted, true, duration);
                try (var stream = result.open()) {
                    var data = stream.read(4096);
                    if (data == null || !data.hasRemaining()) throw new IOException("Converted audio is empty");
                }
                return result;
            } catch (IOException | RuntimeException e) { Files.deleteIfExists(converted); throw e; }
        }
    }

    private static Prepared pcm(LocalTrackLibrary.Source source, Path converted) throws IOException {
        try (var in = new BufferedInputStream(converted == null ? source.open() : Files.newInputStream(converted));
             var pcm = new Pcm(in)) {
            double duration = pcm.duration();
            var data = pcm.read(4096);
            if (data == null || !data.hasRemaining()) throw new IOException("Empty audio");
            return new Prepared(source, converted, false, duration);
        }
    }

    private static Path convert(LocalTrackLibrary.Source source, Path gameDirectory) throws IOException {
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
            String executable = ffmpegExecutable(gameDirectory);
            diagnostics = Files.createTempFile("mte-ffmpeg-", ".log");
            process = new ProcessBuilder(executable, "-nostdin", "-loglevel", "error", "-y",
                    "-hwaccel", "none", "-threads", "1",
                    "-protocol_whitelist", "file,pipe", "-i", input.toAbsolutePath().toString(),
                    "-map", "0:a:0", "-vn", "-sn", "-dn", "-ac", "2", "-ar", "44100",
                    "-c:a", "libvorbis", "-q:a", "5", "-threads", "1", "-f", "ogg",
                    "-fs", Long.toString(LIMIT), output.toAbsolutePath().toString())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(diagnostics.toFile()).start();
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
                    + " (FFmpeg is required for unsupported codecs)", e);
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            if (source.entry() != null && input != null) Files.deleteIfExists(input);
            if (!success && output != null) Files.deleteIfExists(output);
            if (diagnostics != null) Files.deleteIfExists(diagnostics);
        }
    }

    private static String ffmpegExecutable(Path gameDirectory) {
        String explicit = System.getProperty("musictoastenhanced.ffmpeg");
        if (explicit != null && !explicit.isBlank()) return explicit;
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
        return name;
    }

    private static final class Pcm implements AudioStream {
        private final AudioInputStream stream;
        private final AudioFormat format;
        Pcm(InputStream in) throws IOException {
            AudioInputStream decoded;
            try { decoded = AudioSystem.getAudioInputStream(in); }
            catch (UnsupportedAudioFileException e) { throw new IOException("Unsupported audio codec", e); }
            try {
                var src = decoded.getFormat();
                int channels = src.getChannels();
                float rate = src.getSampleRate();
                if (channels < 1 || channels > 2 || !Float.isFinite(rate) || rate <= 0 || rate > 192000)
                    throw new IOException("Unsupported PCM channel count or sample rate");
                format = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, rate, 16, channels, channels * 2, rate, false);
                stream = src.matches(format) ? decoded : AudioSystem.getAudioInputStream(format, decoded);
            } catch (IOException | RuntimeException e) {
                decoded.close();
                throw e;
            }
        }
        double duration() {
            long frames = stream.getFrameLength();
            return frames > 0 ? frames / (double)format.getFrameRate() : Double.NaN;
        }
        @Override public AudioFormat getFormat() { return format; }
        @Override public ByteBuffer read(int size) throws IOException {
            int frame = format.getFrameSize();
            int request = Math.max(frame, size / frame * frame);
            byte[] data = stream.readNBytes(request);
            if (data.length == 0) return ByteBuffer.allocateDirect(0);
            int aligned = data.length / frame * frame;
            if (aligned == 0) return ByteBuffer.allocateDirect(0);
            return ByteBuffer.allocateDirect(aligned).put(data, 0, aligned).flip();
        }
        @Override public void close() throws IOException { stream.close(); }
    }
}
