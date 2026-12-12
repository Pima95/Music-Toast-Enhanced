// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.function.BooleanSupplier;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.sounds.AudioStream;

/** Reopened decoder positioned at an exact PCM frame, with any read-ahead retained. */
public final class PreparedAudioStream implements AudioStream {
    private final AudioStream decoder;
    private final double seconds;
    private ByteBuffer prefix;

    private PreparedAudioStream(AudioStream decoder, double seconds, ByteBuffer prefix) {
        this.decoder = decoder;
        this.seconds = seconds;
        this.prefix = prefix;
    }

    /** Takes ownership of decoder only on success. Caller closes it on failure. */
    public static PreparedAudioStream prepare(AudioStream decoder, double target, BooleanSupplier cancelled) throws IOException {
        AudioFormat format = decoder.getFormat();
        int frameSize = format.getFrameSize();
        double rate = format.getSampleRate();
        if (frameSize <= 0 || !Double.isFinite(rate) || rate <= 0 || !Double.isFinite(target) || target < 0)
            throw new IOException("Unsupported PCM format or seek target");
        long frames = (long)Math.floor(target * rate);
        long remaining = Math.multiplyExact(frames, frameSize);
        // Decoder read() may return more than requested; preserve all surplus whole frames.
        int chunk = Math.max(frameSize, (262144 / frameSize) * frameSize);
        while (!cancelled.getAsBoolean()) {
            int request = remaining >= chunk ? chunk : (int)Math.min(chunk, remaining + frameSize);
            ByteBuffer data = decoder.read(request);
            if (data == null || !data.hasRemaining()) throw new IOException("End of stream before seek target");
            int count = data.remaining();
            if (count % frameSize != 0) throw new IOException("Unaligned PCM data");
            if (remaining < count) {
                data.position(data.position() + (int)remaining);
                return new PreparedAudioStream(decoder, frames / rate, data.slice().order(data.order()));
            }
            remaining -= count;
        }
        throw new IOException("Seek superseded");
    }

    public double seconds() { return seconds; }

    @Override public AudioFormat getFormat() { return decoder.getFormat(); }

    @Override public ByteBuffer read(int size) throws IOException {
        if (prefix != null) {
            ByteBuffer result = prefix;
            prefix = null;
            return result;
        }
        ByteBuffer result = decoder.read(size);
        return result == null || !result.hasRemaining() ? null : result;
    }

    @Override public void close() throws IOException { decoder.close(); }
}
