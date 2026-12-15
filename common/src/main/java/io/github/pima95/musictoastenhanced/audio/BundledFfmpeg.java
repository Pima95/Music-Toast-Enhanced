// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.*;
import java.nio.file.*;
import java.util.Locale;
import java.util.zip.ZipInputStream;

/** Extract the packaged CLI and companion libraries, never loading JNI into the game.
 * No runtime downloads or system installation. */
public final class BundledFfmpeg {
    public static final String VERSION = "8.1.2-1.5.14";
    private static Path executable;
    private static final long LIMIT = 512L * 1024 * 1024;
    private static final long ARCHIVE_LIMIT = 64L * 1024 * 1024;
    private BundledFfmpeg() {}

    public static String platform() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        boolean x64 = arch.equals("amd64") || arch.equals("x86_64");
        boolean arm = arch.equals("aarch64") || arch.equals("arm64");
        if (os.contains("win") && x64) return "windows-x86_64";
        if (os.contains("linux") && (x64 || arm)) return "linux-" + (x64 ? "x86_64" : "arm64");
        if (os.contains("mac") && (x64 || arm)) return "macosx-" + (x64 ? "x86_64" : "arm64");
        return null;
    }

    public static synchronized Path resolve() throws IOException {
        if (executable != null) return executable;
        String platform = platform();
        if (platform == null) return null;
        String archiveName = "ffmpeg-" + VERSION + "-" + platform + ".jar";
        var resource = BundledFfmpeg.class.getResource("/mte-decoder/" + archiveName);
        if (resource == null) return null;
        String prefix = "org/bytedeco/ffmpeg/" + platform + "/";
        String executableName = platform.startsWith("windows") ? "ffmpeg.exe" : "ffmpeg";
        Path directory = Files.createTempDirectory("mte-decoder-");
        directory.toFile().deleteOnExit();
        Path cli = directory.resolve(executableName);
        boolean success = false;
        long total = 0;
        try {
            // Validate the entire compressed archive before parsing any ZIP entries.
            // Use one private staged copy so verification and extraction read the same bytes.
            Path staged = directory.resolve("verified-archive.jar");
            staged.toFile().deleteOnExit();
            var hashes = new java.util.Properties();
            try (var manifest = BundledFfmpeg.class.getResourceAsStream("/mte-decoder/archive-sha256.properties")) {
                if (manifest == null) throw new IOException("Packaged decoder integrity baseline missing");
                hashes.load(manifest);
            }
            try (var in = resource.openStream();
                 var out = Files.newOutputStream(staged, StandardOpenOption.CREATE_NEW, LinkOption.NOFOLLOW_LINKS)) {
                copyVerifiedArchive(in, out, hashes.getProperty(archiveName), ARCHIVE_LIMIT);
            }
            try (var zip = new ZipInputStream(new BufferedInputStream(Files.newInputStream(staged, LinkOption.NOFOLLOW_LINKS)))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.isDirectory() || !entry.getName().startsWith(prefix)) continue;
                String name = entry.getName().substring(prefix.length());
                if (!name.matches("[A-Za-z0-9._+-]+")) continue;
                boolean nativeFile = name.equals(executableName) || name.endsWith(".dll")
                        || name.endsWith(".dylib") || name.matches(".+\\.so(?:\\.[0-9]+)*");
                if (!nativeFile) continue;
                Path out = directory.resolve(name);
                if (Files.exists(out)) throw new IOException("Duplicate decoder resource: " + name);
                out.toFile().deleteOnExit();
                try (var stream = Files.newOutputStream(out, StandardOpenOption.CREATE_NEW)) {
                    byte[] buf = new byte[65536];
                    for (int n; (n = zip.read(buf)) >= 0;) {
                        total += n;
                        if (total > LIMIT) throw new IOException("Packaged decoder exceeds size limit");
                        stream.write(buf, 0, n);
                    }
                }
            }
            }
            Files.delete(staged);
            if (!Files.isRegularFile(cli, LinkOption.NOFOLLOW_LINKS) || Files.size(cli) == 0)
                throw new IOException("Packaged FFmpeg CLI missing for " + platform);
            if (!platform.startsWith("windows") && !cli.toFile().setExecutable(true, true))
                throw new IOException("Cannot make packaged decoder executable");
            executable = cli;
            success = true;
            return cli;
        } finally {
            if (!success) {
                // Never recurse into unexpected directories or mask the original failure.
                try (var files = Files.list(directory)) {
                    for (Path file : files.toList()) {
                        try { Files.deleteIfExists(file); }
                        catch (IOException ignored) { file.toFile().deleteOnExit(); }
                    }
                } catch (IOException ignored) { }
                try { Files.deleteIfExists(directory); } catch (IOException ignored) { }
            }
        }
    }

    static void copyVerifiedArchive(InputStream in, OutputStream out, String expected, long limit) throws IOException {
        if (expected == null || !expected.matches("[0-9a-f]{64}") || limit <= 0)
            throw new IOException("Invalid packaged decoder integrity baseline");
        java.security.MessageDigest digest;
        try { digest = java.security.MessageDigest.getInstance("SHA-256"); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IOException("SHA-256 unavailable", e); }
        byte[] buffer = new byte[65536];
        long total = 0;
        for (int n; (n = in.read(buffer)) != -1;) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Decoder verification interrupted");
            if (n > limit - total) throw new IOException("Packaged decoder archive exceeds size limit");
            total += n;
            digest.update(buffer, 0, n);
            out.write(buffer, 0, n);
        }
        if (total == 0 || !java.util.HexFormat.of().formatHex(digest.digest()).equals(expected))
            throw new IOException("Packaged decoder archive hash mismatch; refusing extraction");
    }

    public static synchronized boolean owns(String path) {
        return executable != null && executable.toString().equals(path);
    }

    public static void configure(ProcessBuilder process, String path) {
        configure(process, path, Path.of(path).toAbsolutePath().getParent());
    }

    /** Do not pass arbitrary inherited credentials, proxy or dynamic-loader settings.
     * This is environment hygiene, not a restriction on OS permissions. */
    public static void configure(ProcessBuilder process, String path, Path workspace) {
        Path directory = Path.of(path).toAbsolutePath().getParent();
        process.directory(workspace.toFile());
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        configureEnvironment(process.environment(), os, directory.toString(), workspace.toString());
    }

    static void configureEnvironment(java.util.Map<String, String> env, String os, String directory, String workspace) {
        boolean windows = os.contains("win");
        boolean mac = os.contains("mac");
        var system = new java.util.HashMap<String, String>();
        if (windows) {
            for (var entry : env.entrySet()) {
                String key = entry.getKey();
                if (key.equalsIgnoreCase("SystemRoot") || key.equalsIgnoreCase("WINDIR")
                        || key.equalsIgnoreCase("SystemDrive"))
                    system.put(key, entry.getValue());
            }
        }
        env.clear();
        env.putAll(system);
        if (windows) {
            String root = system.entrySet().stream()
                    .filter(e -> e.getKey().equalsIgnoreCase("SystemRoot"))
                    .map(java.util.Map.Entry::getValue).findFirst().orElse("");
            env.put("PATH", directory + (root.isEmpty() ? "" : ";" + root + "\\System32;" + root));
            env.put("TEMP", workspace);
            env.put("TMP", workspace);
        } else {
            env.put("PATH", directory + ":/usr/bin:/bin");
            env.put(mac ? "DYLD_LIBRARY_PATH" : "LD_LIBRARY_PATH", directory);
            env.put("TMPDIR", workspace);
            env.put("LANG", "C");
            env.put("LC_ALL", "C");
        }
    }
}
