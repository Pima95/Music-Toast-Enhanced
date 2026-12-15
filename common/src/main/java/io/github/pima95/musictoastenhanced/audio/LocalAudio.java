// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import javax.sound.sampled.*;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import io.github.pima95.musictoastenhanced.music.LocalTrackLibrary;

/** Native Vorbis or Java Sound PCM, with optional local FFmpeg for other codecs. */
public final class LocalAudio {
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
        return prepare(source, gameDirectory, () -> false);
    }

    public static Prepared prepare(LocalTrackLibrary.Source source, Path gameDirectory,
                                   java.util.function.BooleanSupplier cancelled) throws IOException {
        // Native fast path for compatible local (including previously saved) audio.
        // HTTPS import itself still normalizes with the separate decoder.
        if (!Boolean.getBoolean("musictoastenhanced.forceTranscodeLocal")) {
            NativeAudioFormat.Snapshot nativeAudio = null;
            boolean accepted = false;
            try {
                nativeAudio = FfmpegDecoder.snapshotNative(source, cancelled);
                if (nativeAudio != null) {
                    var result = new Prepared(source, nativeAudio.file(), nativeAudio.vorbis(), nativeAudio.duration());
                    validate(result);
                    FfmpegDecoder.checkRequest(null, cancelled);
                    accepted = true;
                    return result;
                }
            } catch (InterruptedIOException e) { throw e; }
            catch (IOException | RuntimeException incompatible) {
                FfmpegDecoder.checkRequest(null, cancelled);
            } finally {
                if (!accepted && nativeAudio != null) Files.deleteIfExists(nativeAudio.file());
            }
        }
        // Normalize incompatible inputs in the bounded separate decoder.
        Path converted = null;
        Exception vorbisFailure;
        try {
            converted = FfmpegDecoder.convert(source, gameDirectory, cancelled);
            double duration;
            try (var in = new BufferedInputStream(Files.newInputStream(converted))) {
                duration = OggVorbisDuration.read(in);
            }
            var result = new Prepared(source, converted, true, duration);
            validate(result);
            FfmpegDecoder.checkRequest(null, cancelled);
            return result;
        } catch (IOException | RuntimeException e) {
            vorbisFailure = e;
            if (converted != null) Files.deleteIfExists(converted);
            if (e instanceof InterruptedIOException interrupted) throw interrupted;
            FfmpegDecoder.checkRequest(null, cancelled);
        }
        // Noncanonical/unsupported inputs are never given to Java Sound directly.
        // Retry through FFmpeg's fixed demuxer and resource/protocol restrictions.
        // PCM files exceeding the existing 256 MiB cache-input ceiling are rejected.
        Path wave = null;
        try {
            wave = FfmpegDecoder.convertPcm(source, gameDirectory, cancelled);
            var result = pcm(source, wave);
            FfmpegDecoder.checkRequest(null, cancelled);
            io.github.pima95.musictoastenhanced.MusicToastEnhanced.LOGGER.info(
                    "Local audio prepared using bounded PCM compatibility fallback");
            return result;
        } catch (IOException | RuntimeException e) {
            if (wave != null) Files.deleteIfExists(wave);
            if (e instanceof InterruptedIOException interrupted) throw interrupted;
            var failure = new IOException("Vorbis preparation failed (" + vorbisFailure.getClass().getSimpleName()
                    + "); PCM fallback failed (" + e.getMessage() + ")", e);
            failure.addSuppressed(vorbisFailure);
            throw failure;
        }
    }

    private static void validate(Prepared result) throws IOException {
        try (var stream = result.open()) {
            var format = stream.getFormat();
            if (format.getChannels() < 1 || format.getChannels() > 2
                    || !Float.isFinite(format.getSampleRate()) || format.getSampleRate() <= 0
                    || format.getSampleRate() > 192000 || format.getFrameSize() <= 0)
                throw new IOException("Unsupported prepared audio format");
            var data = stream.read(4096);
            if (data == null || !data.hasRemaining()) throw new IOException("Prepared audio is empty");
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
