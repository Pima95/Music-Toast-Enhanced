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
            testEnvironment();
            System.out.println("Decoder archive integrity, size and environment checks passed");
        } catch (IOException | java.security.NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    private static void testEnvironment() {
        for (String os : java.util.List.of("windows 11", "linux", "mac os x")) {
            var env = new java.util.HashMap<String, String>();
            env.put("SystemRoot", "C:\\Windows");
            env.put("PATH", "untrusted-directory");
            env.put("LD_PRELOAD", "untrusted");
            env.put("DYLD_INSERT_LIBRARIES", "untrusted");
            env.put("FFREPORT", "untrusted");
            env.put("HTTPS_PROXY", "untrusted");
            env.put("EXAMPLE_SECRET", "test-value");
            String directory = os.startsWith("win") ? "C:\\private\\decoder" : "/private/decoder";
            String workspace = os.startsWith("win") ? "C:\\private\\session" : "/private/session";
            BundledFfmpeg.configureEnvironment(env, os, directory, workspace);
            if (env.values().stream().anyMatch(v -> v.contains("untrusted") || v.contains("test-value")))
                throw new AssertionError("Unexpected inherited decoder environment");
            if (!env.get("PATH").startsWith(directory)) throw new AssertionError("Wrong executable search path");
            if (os.startsWith("win")) {
                if (!workspace.equals(env.get("TEMP")) || !"C:\\Windows".equals(env.get("SystemRoot")))
                    throw new AssertionError("Windows runtime environment missing");
            } else {
                if (!workspace.equals(env.get("TMPDIR")) || !directory.equals(env.get(os.startsWith("mac")
                        ? "DYLD_LIBRARY_PATH" : "LD_LIBRARY_PATH")))
                    throw new AssertionError("Unix runtime environment missing");
            }
        }
    }
    private static void reject(byte[] data, String hash, long limit) {
        try {
            BundledFfmpeg.copyVerifiedArchive(new ByteArrayInputStream(data), OutputStream.nullOutputStream(), hash, limit);
            throw new AssertionError("Invalid archive accepted");
        } catch (IOException expected) { }
    }
}
