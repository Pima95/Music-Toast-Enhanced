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
        // Normalize all untrusted local formats in the bounded separate decoder,
        // rather than passing original container data into the game JVM.
        Path converted = FfmpegDecoder.convert(source, gameDirectory);
        try {
            double duration;
            try (var in = new BufferedInputStream(Files.newInputStream(converted))) {
                duration = OggVorbisDuration.read(in);
            }
            var result = new Prepared(source, converted, true, duration);
            try (var stream = result.open()) {
                var data = stream.read(4096);
                if (stream.getFormat().getChannels() != 2 || data == null || !data.hasRemaining())
                    throw new IOException("Converted audio is empty or invalid");
            }
            return result;
        } catch (IOException | RuntimeException e) { Files.deleteIfExists(converted); throw e; }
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
