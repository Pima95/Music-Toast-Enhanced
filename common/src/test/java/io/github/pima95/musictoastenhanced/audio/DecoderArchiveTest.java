// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.*;
import java.util.Arrays;

public final class DecoderArchiveTest {
    private DecoderArchiveTest() {}
    public static void run() {
        byte[] fixture = {1, 2, 3, 4};
        try {
            String hash = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(fixture));
            var output = new ByteArrayOutputStream();
            BundledFfmpeg.copyVerifiedArchive(new ByteArrayInputStream(fixture), output, hash, 4);
            if (!Arrays.equals(fixture, output.toByteArray())) throw new AssertionError("Verified archive copy differs");
            reject(new byte[]{1, 2, 3, 5}, hash, 4);
            reject(fixture, hash, 3);
            reject(fixture, null, 4);
            reject(new byte[0], hash, 4);
            System.out.println("Decoder archive integrity and size checks passed");
        } catch (IOException | java.security.NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    private static void reject(byte[] data, String hash, long limit) {
        try {
            BundledFfmpeg.copyVerifiedArchive(new ByteArrayInputStream(data), OutputStream.nullOutputStream(), hash, limit);
            throw new AssertionError("Invalid archive accepted");
        } catch (IOException expected) { }
    }
}
