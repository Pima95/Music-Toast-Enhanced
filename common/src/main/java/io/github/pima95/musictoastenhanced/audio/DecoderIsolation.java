// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Explicit containment profiles. No automatic fallback from a requested sandbox. */
public final class DecoderIsolation {
    private static final Path BWRAP = Path.of("/usr/bin/bwrap");
    private DecoderIsolation() {}

    public static boolean required() throws IOException {
        String mode = System.getProperty("musictoastenhanced.decoderIsolation", "compatibility");
        if ("compatibility".equals(mode)) return false;
        if ("windows-appcontainer".equals(mode)) {
            if (!"windows-x86_64".equals(BundledFfmpeg.platform()))
                throw new IOException("Windows AppContainer development mode requires Windows x64");
            windowsHelper();
            return true;
        }
        if (!"linux-bwrap".equals(mode)) throw new IOException("Unknown decoder isolation mode");
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux"))
            throw new IOException("Requested decoder isolation is not supported on this OS");
        if (!Files.isRegularFile(BWRAP) || !Files.isExecutable(BWRAP))
            throw new IOException("Linux decoder isolation requires system /usr/bin/bwrap");
        return true;
    }

    static boolean windowsMode() {
        return "windows-appcontainer".equals(System.getProperty("musictoastenhanced.decoderIsolation", "compatibility"));
    }

    // Development-only trust anchor: supplied by the maintainer from a trusted local
    // build. Never discover a helper on PATH or download one. Hash equality is not
    // publisher authentication and does not defend against an arbitrary local writer.
    private static Path windowsHelper() throws IOException {
        String configured = System.getProperty("musictoastenhanced.windowsHelper");
        String hash = System.getProperty("musictoastenhanced.windowsHelperSha256");
        if (configured == null || configured.isBlank() || hash == null || !hash.matches("[0-9a-f]{64}"))
            throw new IOException("Windows isolation requires an explicit helper and SHA-256");
        Path path;
        try {
            path = Path.of(configured);
            if (!path.isAbsolute()) throw new IOException("Windows helper path must be absolute");
            path = ordinary(path);
        } catch (InvalidPathException e) { throw new IOException("Invalid Windows helper path", e); }
        if (!path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".exe"))
            throw new IOException("Windows helper must be an executable");
        try (var in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[65536];
            long total = 0;
            for (int n; (n = in.read(buffer)) != -1;) {
                if (Thread.currentThread().isInterrupted()) throw new IOException("Helper verification interrupted");
                total += n;
                if (total > 16L * 1024 * 1024) throw new IOException("Windows helper too large");
                digest.update(buffer, 0, n);
            }
            if (total == 0 || !java.util.HexFormat.of().formatHex(digest.digest()).equals(hash))
                throw new IOException("Windows helper hash mismatch");
        } catch (java.security.NoSuchAlgorithmException e) { throw new IOException("SHA-256 unavailable", e); }
        return path;
    }

    static List<String> wrapWindows(String executable, Path input, Path output, String format, boolean pcm) throws IOException {
        if (!BundledFfmpeg.owns(executable)) throw new IOException("Windows isolation requires packaged FFmpeg");
        Path decoder = Path.of(executable).toRealPath();
        input = ordinary(input);
        output = ordinary(output);
        if (input.equals(output) || !input.getParent().equals(output.getParent())
                || !input.getParent().getFileName().toString().startsWith("mte-audio-session-")
                || !input.getFileName().toString().startsWith("mte-input-")
                || !output.getFileName().toString().startsWith("mte-audio-"))
            throw new IOException("Invalid generated Windows isolation paths");
        // The helper constructs the fixed FFmpeg argument vector itself.
        return List.of(windowsHelper().toString(), "--convert", decoder.toString(),
                input.toString(), output.toString(), format, pcm ? "pcm" : "vorbis");
    }

    static void configureWindowsHelper(ProcessBuilder builder) throws IOException {
        String local = System.getenv("LOCALAPPDATA");
        if (local == null || local.isBlank()) throw new IOException("LOCALAPPDATA unavailable for Windows isolation");
        Path root = Path.of(System.getProperty("java.io.tmpdir")).toRealPath();
        builder.environment().put("LOCALAPPDATA", local);
        builder.environment().put("TEMP", root.toString());
        builder.environment().put("TMP", root.toString());
    }

    static List<String> wrap(List<String> command, Path input, Path output) throws IOException {
        Path executable = ordinary(Path.of(command.getFirst()));
        input = ordinary(input);
        output = ordinary(output);
        if (input.equals(output) || !input.getParent().equals(output.getParent())
                || executable.getParent().equals(input.getParent()))
            throw new IOException("Invalid isolation paths");
        // Mount only system library directories, the verified decoder directory,
        // and the two individual media files. Never mount home, game or session root.
        var args = new ArrayList<>(List.of(BWRAP.toString(), "--unshare-user", "--disable-userns",
                "--unshare-pid", "--unshare-net", "--unshare-ipc", "--unshare-uts",
                "--cap-drop", "ALL", "--die-with-parent", "--new-session", "--clearenv",
                "--proc", "/proc", "--dev", "/dev", "--size", "16777216", "--tmpfs", "/tmp"));
        for (String lib : List.of("/lib", "/lib64", "/usr/lib", "/usr/lib64"))
            if (Files.isDirectory(Path.of(lib))) args.addAll(List.of("--ro-bind", lib, lib));
        if (Files.isRegularFile(Path.of("/etc/ld.so.cache")))
            args.addAll(List.of("--ro-bind", "/etc/ld.so.cache", "/etc/ld.so.cache"));
        String decoder = "/mte-decoder/" + executable.getFileName();
        String in = "/mte-io/" + input.getFileName(), out = "/mte-io/" + output.getFileName();
        args.addAll(List.of("--ro-bind", executable.getParent().toString(), "/mte-decoder",
                "--ro-bind", input.toString(), in, "--bind", output.toString(), out,
                "--chdir", "/mte-io", "--setenv", "PATH", "/mte-decoder",
                "--setenv", "LD_LIBRARY_PATH", "/mte-decoder",
                "--setenv", "TMPDIR", "/tmp", "--setenv", "LANG", "C", "--setenv", "LC_ALL", "C",
                "--", decoder));
        for (String argument : command.subList(1, command.size())) {
            if (argument.equals(input.toString())) args.add(in);
            else if (argument.equals(output.toString())) args.add(out);
            else args.add(argument);
        }
        return List.copyOf(args);
    }

    private static Path ordinary(Path path) throws IOException {
        Path normalized = path.toAbsolutePath().normalize();
        if (!Files.isRegularFile(normalized, LinkOption.NOFOLLOW_LINKS)
                || !normalized.toRealPath().equals(normalized))
            throw new IOException("Unexpected linked isolation path");
        return normalized;
    }
}
