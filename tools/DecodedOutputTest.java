// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.*;
import java.util.Arrays;

/** Exercise the actual post-conversion gate using real, small codec fixtures. */
public final class DecodedOutputTest {
    private DecodedOutputTest() {}
    public static void verify(Path ogg, Path wave, Path root) throws Exception {
        NativeAudioFormat.validateDecoded(ogg, false, null, () -> false);
        NativeAudioFormat.validateDecoded(wave, true, null, () -> false);
        byte[] o = bounded(ogg), w = bounded(wave);
        byte[] badCrc = o.clone();
        badCrc[badCrc.length - 1] ^= 1;
        reject(root, badCrc, false);
        reject(root, Arrays.copyOf(o, o.length - 1), false);
        reject(root, Arrays.copyOf(o, o.length + 1), false);
        reject(root, Arrays.copyOf(w, w.length - 1), true);
        byte[] trailing = Arrays.copyOf(w, w.length + 4);
        // Keep the outer RIFF size consistent; the data chunk still ends early.
        int riff = trailing.length - 8;
        for (int i=0;i<4;i++) trailing[4+i]=(byte)(riff >>> (8*i));
        reject(root, trailing, true);
        byte[] badFormat = w.clone();
        // Locate the actual fmt chunk without assuming a fixed chunk order.
        int pos = 12;
        boolean found = false;
        while (pos + 8 <= badFormat.length) {
            int n = java.nio.ByteBuffer.wrap(badFormat, pos + 4, 4)
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt();
            if (n < 0 || n > badFormat.length - pos - 8) break;
            if (badFormat[pos]=='f' && badFormat[pos+1]=='m' && badFormat[pos+2]=='t' && badFormat[pos+3]==' ') {
                badFormat[pos+8]=3; // float encoding instead of integer PCM
                found=true; break;
            }
            pos += 8+n+(n&1);
        }
        if (!found) throw new AssertionError("Synthetic WAV fmt missing");
        reject(root,badFormat,true);
        for (boolean pcm : new boolean[]{true,false}) {
            Path input = pcm ? wave : ogg;
            try {
                NativeAudioFormat.validateDecoded(input, pcm, null, () -> true);
                throw new AssertionError("Cancelled output validation accepted");
            } catch (InterruptedIOException expected) {}
            try {
                NativeAudioFormat.validateDecoded(input, pcm, System.nanoTime()-1, () -> false);
                throw new AssertionError("Expired output validation accepted");
            } catch (FfmpegDecoder.ConversionTimeoutException expected) {}
        }
        // A pinned legacy broker may include the usual LIST/INFO metadata.
        // Add a small valid JUNK chunk ahead of data to the canonical fixture
        // and require the native eligibility parser to accept the same bytes.
        int dataOffset = 12;
        while (dataOffset + 8 <= w.length && !(w[dataOffset]=='d' && w[dataOffset+1]=='a'
                && w[dataOffset+2]=='t' && w[dataOffset+3]=='a')) {
            int n = java.nio.ByteBuffer.wrap(w, dataOffset+4, 4)
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt();
            dataOffset += 8 + n + (n & 1);
        }
        if (dataOffset + 8 > w.length) throw new AssertionError("Synthetic WAV data missing");
        byte[] withChunk = new byte[w.length + 12];
        System.arraycopy(w, 0, withChunk, 0, dataOffset);
        System.arraycopy(new byte[]{'J','U','N','K',4,0,0,0,0,0,0,0}, 0, withChunk, dataOffset, 12);
        System.arraycopy(w, dataOffset, withChunk, dataOffset+12, w.length-dataOffset);
        java.nio.ByteBuffer.wrap(withChunk).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(4, withChunk.length-8);
        Path metadataWave = Files.createTempFile(root, "legacy-metadata-", ".wav");
        try {
            Files.write(metadataWave, withChunk);
            NativeAudioFormat.validateDecoded(metadataWave, true, null, () -> false);
            var snapshot = NativeAudioFormat.inspect(metadataWave, "wav", () -> false);
            if (snapshot.vorbis() || Math.abs(snapshot.duration()-1.5) > 0.2)
                throw new AssertionError("Bounded legacy WAV chunk rejected");
            withChunk[dataOffset] = 'X';
            reject(root, withChunk, true);
            Files.write(metadataWave, withChunk);
            try {
                NativeAudioFormat.inspect(metadataWave, "wav", () -> false);
                throw new AssertionError("Unknown ancillary WAV chunk admitted natively");
            } catch (IOException expected) {}
        } finally { Files.delete(metadataWave); }
        String privateData = "FFmpeg exit 1073741845: l != csub; https://example.invalid/private C:/secret/private.ogg";
        byte[] diagnostics = privateData.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        String direct = DecoderDiagnostics.describe(0x40000015, false, new byte[0]);
        String broker = DecoderDiagnostics.describe(1, true, diagnostics);
        if (!direct.contains("0x40000015") || !direct.contains("fatal application exit")
                || !broker.contains("0x40000015") || !broker.contains("Vorbis assertion")
                || broker.contains("private") || broker.contains("https"))
            throw new AssertionError("Unsafe or incomplete decoder diagnostics");
        System.out.println("Bounded legacy WAV ancillary chunks and privacy-preserving native exit diagnostics passed");
        System.out.println("Decoded output validation: real OGG/PCM accepted; CRC, truncation, trailing payload, wrong encoding, cancellation and deadline rejected");
    }
    private static byte[] bounded(Path path) throws IOException {
        if (Files.size(path) > 1024*1024) throw new AssertionError("Unexpected synthetic fixture size");
        return Files.readAllBytes(path);
    }
    private static void reject(Path root, byte[] bytes, boolean pcm) throws IOException {
        Path path=Files.createTempFile(root,"invalid-output-",pcm?".wav":".ogg");
        try {
            Files.write(path,bytes);
            try {
                NativeAudioFormat.validateDecoded(path,pcm,null,()->false);
                throw new AssertionError("Malformed normalized output accepted");
            } catch (IOException expected) {}
        } finally { Files.delete(path); }
    }
}
