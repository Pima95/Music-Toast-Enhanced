// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.*;
import java.nio.file.*;
import java.util.function.BooleanSupplier;

/** Conservative native eligibility; structural checks are not a codec sandbox. */
public final class NativeAudioFormat {
    private NativeAudioFormat() {}
    public record Snapshot(Path file, boolean vorbis, double duration) {}
    static boolean supports(String ext) { return ext.equals("ogg") || ext.equals("oga") || ext.equals("wav"); }
    static long limit(String ext) { return (ext.equals("wav") ? 256L : 128L) * 1024 * 1024; }
    private static final int[] CRC = new int[256];
    static {
        for (int i = 0; i < 256; i++) {
            int v = i << 24;
            for (int bit = 0; bit < 8; bit++) v = (v << 1) ^ (v < 0 ? 0x04c11db7 : 0);
            CRC[i] = v;
        }
    }
    private static long le(byte[] a, int offset, int count) {
        long value = 0;
        for (int i = 0; i < count; i++) value |= (long)(a[offset + i] & 255) << (8 * i);
        return value;
    }
    private static boolean ascii(byte[] a, int offset, String value) {
        for (int i = 0; i < value.length(); i++) if (a[offset + i] != value.charAt(i)) return false;
        return true;
    }
    private static void require(boolean valid) throws IOException {
        if (!valid) throw new IOException("Media is not eligible for native playback");
    }
    private static void read(InputStream in, byte[] bytes, int count) throws IOException {
        require(in.readNBytes(bytes, 0, count) == count);
    }
    static Snapshot inspect(Path path, String ext, BooleanSupplier cancelled) throws IOException {
        return inspect(path, ext, null, cancelled, false);
    }

    /** A normalized decoder result is untrusted until checked, even after sandbox exit. */
    static void validateDecoded(Path path, boolean pcm, Long deadline, BooleanSupplier cancelled) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Invalid decoded audio file type");
        if (!pcm) {
            inspect(path, "ogg", deadline, cancelled, true);
            return;
        }
        long length = Files.size(path);
        require(length > 44 && length <= limit("wav"));
        try (var in = new BufferedInputStream(Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS))) {
            decodedWave(in, length, deadline, cancelled);
        }
        JavaAudioDecoder.checkRequest(deadline, cancelled);
    }

    public static Snapshot inspect(Path path, String ext, Long deadline, BooleanSupplier cancelled) throws IOException {
        return inspect(path, ext, deadline, cancelled, false);
    }
    private static Snapshot inspect(Path path, String ext, Long deadline, BooleanSupplier cancelled,
                                    boolean normalized) throws IOException {
        require(supports(ext));
        long length = Files.size(path);
        require(length > 0 && length <= limit(ext));
        try (var in = new BufferedInputStream(Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS))) {
            double duration;
            if (ext.equals("wav")) {
                in.mark(44);
                try { duration = wave(in, length); }
                catch (IOException incompatible) {
                    in.reset();
                    duration = decodedWave(in, length, deadline, cancelled);
                }
            } else duration = vorbis(in, length, deadline, cancelled, normalized);
            require(Double.isFinite(duration) && duration > 0 && duration <= 7200);
            JavaAudioDecoder.checkRequest(deadline, cancelled);
            return new Snapshot(path, !ext.equals("wav"), duration);
        }
    }
    private static int crc(int v, byte[] b, int n) {
        for (int i = 0; i < n; i++) v = (v << 8) ^ CRC[((v >>> 24) ^ (b[i] & 255)) & 255];
        return v;
    }
    private static double vorbis(InputStream in, long length, Long deadline, BooleanSupplier cancelled,
                                 boolean normalized) throws IOException {
        byte[] h = new byte[27], laces = new byte[255], body = new byte[65025], prefix = new byte[30];
        long consumed = 0, serial = -1, sequence = 0, rate = 0, lastGranule = 0;
        int packet = 0, packetBytes = 0;
        while (consumed < length) {
            JavaAudioDecoder.checkRequest(deadline, cancelled);
            read(in, h, 27);
            require(ascii(h, 0, "OggS") && h[4] == 0);
            int flags = h[5] & 255, count = h[26] & 255;
            require((flags & ~7) == 0 && count > 0 && ((flags & 1) != 0) == (packetBytes != 0)
                    && ((flags & 2) != 0) == (sequence == 0));
            if (sequence == 0) serial = le(h, 14, 4);
            require(le(h, 14, 4) == serial && le(h, 18, 4) == sequence++);
            long granule = le(h, 6, 8);
            require(granule == -1 || granule >= lastGranule);
            if (granule >= 0) lastGranule = granule;
            read(in, laces, count);
            int size = 0;
            for (int i = 0; i < count; i++) size += laces[i] & 255;
            consumed += 27L + count + size;
            require(consumed <= length);
            read(in, body, size);
            long checksum = le(h, 22, 4);
            java.util.Arrays.fill(h, 22, 26, (byte)0);
            require(Integer.toUnsignedLong(crc(crc(crc(0, h, 27), laces, count), body, size)) == checksum);
            int offset = 0;
            for (int i = 0; i < count; i++) {
                int n = laces[i] & 255;
                require(n <= 1048576 - packetBytes);
                int copy = Math.min(n, Math.max(0, prefix.length - packetBytes));
                if (copy > 0) System.arraycopy(body, offset, prefix, packetBytes, copy);
                packetBytes += n;
                offset += n;
                if (n == 255) continue;
                if (packet < 3) {
                    require(packetBytes >= 7 && prefix[0] == (packet == 0 ? 1 : packet == 1 ? 3 : 5)
                            && ascii(prefix, 1, "vorbis"));
                    if (packet == 0) {
                        require(sequence == 1 && count == 1 && packetBytes == 30 && le(prefix, 7, 4) == 0);
                        int channels = prefix[11] & 255;
                        rate = le(prefix, 12, 4);
                        int small = prefix[28] & 15, large = (prefix[28] & 255) >>> 4;
                        require(channels >= 1 && channels <= 2 && rate >= 8000 && rate <= 192000
                                && small >= 6 && large >= small && large <= 13 && prefix[29] == 1);
                        if (normalized) require(channels == 2 && rate == 44100);
                    }
                } else require(packetBytes > 0 && (prefix[0] & 1) == 0);
                packet++;
                packetBytes = 0;
            }
            if ((flags & 4) != 0) {
                require(packetBytes == 0 && packet > 3 && granule > 0 && rate > 0
                        && consumed == length && in.read() == -1);
                return (double)granule / rate;
            }
        }
        throw new IOException("Missing Vorbis end of stream");
    }
    // Legacy releases may include a short LIST/INFO metadata chunk in its WAV.
    // Validate the container directly before handing it to the JVM audio parser.
    // The converter specifies stereo, 44.1 kHz, signed 16-bit little-endian PCM.
    // Allow bounded ancillary chunks ahead of data, not a second fmt/data chunk,
    // a trailing payload, RF64, extensible PCM or an arbitrary audio encoding.
    private static double decodedWave(InputStream in, long length, Long deadline,
                                    BooleanSupplier cancelled) throws IOException {
        byte[] riff = new byte[12], chunk = new byte[8], fmt = new byte[18];
        read(in, riff, riff.length);
        require(ascii(riff, 0, "RIFF") && le(riff, 4, 4) + 8 == length && ascii(riff, 8, "WAVE"));
        long position = 12, ancillary = 0;
        boolean format = false;
        int chunks = 0;
        while (position < length) {
            JavaAudioDecoder.checkRequest(deadline, cancelled);
            require(++chunks <= 64 && length - position >= 8);
            read(in, chunk, 8);
            position += 8;
            long size = le(chunk, 4, 4), padded = size + (size & 1);
            require(padded <= length - position);
            if (ascii(chunk, 0, "fmt ")) {
                require(!format && (size == 16 || size == 18));
                read(in, fmt, (int) size);
                require(le(fmt, 0, 2) == 1 && le(fmt, 2, 2) == 2 && le(fmt, 4, 4) == 44100
                        && le(fmt, 8, 4) == 176400 && le(fmt, 12, 2) == 4 && le(fmt, 14, 2) == 16
                        && (size == 16 || le(fmt, 16, 2) == 0));
                format = true;
            } else if (ascii(chunk, 0, "data")) {
                require(format && size > 0 && size % 4 == 0 && position + size == length
                        && size / 176400.0 <= 7200);
                // PCM payload is arbitrary sample bytes. Read it in bounded blocks
                // to detect premature EOF, and honor cancellation/deadlines.
                byte[] buffer = new byte[65536];
                long remaining = size;
                while (remaining > 0) {
                    JavaAudioDecoder.checkRequest(deadline, cancelled);
                    int n = (int)Math.min(buffer.length, remaining);
                    read(in, buffer, n);
                    remaining -= n;
                }
                require(in.read() == -1);
                return size / 176400.0;
            } else {
                require(ascii(chunk, 0, "LIST") || ascii(chunk, 0, "JUNK"));
                ancillary += 8 + padded;
                require(ancillary <= 65536);
                in.skipNBytes(padded);
            }
            position += padded;
        }
        throw new IOException("Missing normalized PCM data");
    }

    // Only canonical little-endian 16-bit mono/stereo PCM; other WAV variants fall back.
    private static double wave(InputStream in, long length) throws IOException {
        byte[] h = new byte[44];
        read(in, h, 44);
        require(ascii(h, 0, "RIFF") && le(h, 4, 4) + 8 == length && ascii(h, 8, "WAVE")
                && ascii(h, 12, "fmt ") && le(h, 16, 4) == 16 && le(h, 20, 2) == 1
                && ascii(h, 36, "data") && le(h, 34, 2) == 16);
        long channels = le(h, 22, 2), rate = le(h, 24, 4), frame = le(h, 32, 2), bytes = le(h, 40, 4);
        require(channels >= 1 && channels <= 2 && rate >= 8000 && rate <= 192000 && frame == channels * 2
                && le(h, 28, 4) == rate * frame && bytes > 0 && bytes % frame == 0 && bytes + 44 == length);
        return (double)(bytes / frame) / rate;
    }
}
