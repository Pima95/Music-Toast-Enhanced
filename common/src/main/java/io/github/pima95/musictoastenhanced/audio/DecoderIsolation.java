// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Explicit Linux containment profile. No automatic fallback from a requested sandbox. */
public final class DecoderIsolation {
    private static final Path BWRAP = Path.of("/usr/bin/bwrap");
    private DecoderIsolation() {}

    public static boolean required() throws IOException {
        String mode = System.getProperty("musictoastenhanced.decoderIsolation", "compatibility");
        if ("compatibility".equals(mode)) return false;
        if (!"linux-bwrap".equals(mode)) throw new IOException("Unknown decoder isolation mode");
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux"))
            throw new IOException("Requested decoder isolation is not supported on this OS");
        if (!Files.isRegularFile(BWRAP) || !Files.isExecutable(BWRAP))
            throw new IOException("Linux decoder isolation requires system /usr/bin/bwrap");
        return true;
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
