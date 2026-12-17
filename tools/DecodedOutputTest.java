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
