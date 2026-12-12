// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.IOException;
import java.io.InputStream;

/** Read the Vorbis sample rate and EOS granule of a single logical Ogg stream.
 * No decoding, native audio calls, or whole-file allocation. Unknown formats return NaN.
 */
public final class OggVorbisDuration {
    private OggVorbisDuration() {}
    private static final long MAX_BYTES = 128L * 1024 * 1024;

    private static long little(byte[] a, int offset, int count) {
        long value = 0;
        for (int i = 0; i < count; i++) value |= (long)(a[offset + i] & 255) << (8 * i);
        return value;
    }

    public static double read(InputStream input) throws IOException {
        long serial = -1, sampleRate = 0, consumed = 0;
        boolean first = true;
        while (consumed < MAX_BYTES) {
            byte[] header = input.readNBytes(27);
            if (header.length != 27 || header[0] != 'O' || header[1] != 'g'
                    || header[2] != 'g' || header[3] != 'S' || header[4] != 0) return Double.NaN;
            int flags = header[5] & 255;
            long granule = little(header, 6, 8), stream = little(header, 14, 4);
            int count = header[26] & 255;
            byte[] segments = input.readNBytes(count);
            if (segments.length != count) return Double.NaN;
            int size = 0;
            for (byte b : segments) size += b & 255;
            consumed += 27L + count + size;
            if (consumed > MAX_BYTES) return Double.NaN;
            if (first) {
                if ((flags & 2) == 0 || (flags & 1) != 0 || count == 0
                        || (segments[0] & 255) < 30 || size < 30) return Double.NaN;
                byte[] id = input.readNBytes(30);
                if (id.length != 30 || id[0] != 1 || id[1] != 'v' || id[2] != 'o'
                        || id[3] != 'r' || id[4] != 'b' || id[5] != 'i' || id[6] != 's'
                        || little(id, 7, 4) != 0 || (id[11] & 255) == 0) return Double.NaN;
                sampleRate = little(id, 12, 4);
                if (sampleRate <= 0) return Double.NaN;
                serial = stream;
                first = false;
                input.skipNBytes(size - 30L);
            } else {
                if (stream != serial || (flags & 2) != 0) return Double.NaN;
                input.skipNBytes(size);
            }
            if ((flags & 4) != 0) {
                // Refuse chained or multiplexed streams rather than misreport their length.
                if (granule <= 0 || input.read() != -1) return Double.NaN;
                return (double)granule / sampleRate;
            }
        }
        return Double.NaN;
    }
}
