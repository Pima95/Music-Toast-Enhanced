// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.IOException;
import java.nio.file.*;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Opt-in Linux kernel boundary tests. Only disposable data and local namespace checks. */
public final class DecoderIsolationTest {
    public static void main(String[] args) throws Exception {
        if (!DecoderIsolation.required()) throw new AssertionError("Strict isolation not selected");
        Path root = Files.createTempDirectory("mte-isolation-fixture-").toRealPath();
        try {
            Path tools = Files.createDirectory(root.resolve("tools"));
            Path shell = Files.copy(Path.of("/bin/sh").toRealPath(), tools.resolve("probe"));
            Path readlink = Files.copy(Path.of("/usr/bin/readlink").toRealPath(), tools.resolve("readlink"));
            if (!shell.toFile().setExecutable(true, true) || !readlink.toFile().setExecutable(true, true))
                throw new IOException("Cannot execute disposable fixture");
            Path media = Files.createDirectory(root.resolve("media"));
            Path input = Files.writeString(media.resolve("input.ogg"), "fixture");
            Path output = Files.createFile(media.resolve("output.ogg"));
            Path privateData = Files.writeString(media.resolve("not-exposed.txt"), "preserve");
            String net = Files.readSymbolicLink(Path.of("/proc/self/ns/net")).toString();
            String script = """
                set -eu
                [ "$(readlink /proc/self/ns/net)" != "$4" ]
                [ ! -e "$3" ]
                [ ! -e /mte-io/not-exposed.txt ]
                [ "$(cat_input=; IFS= read -r cat_input < "$1" || :; printf '%s' "$cat_input")" = fixture ]
                if (printf changed > "$1") 2>/dev/null; then exit 31; fi
                if (printf changed > /mte-decoder/probe) 2>/dev/null; then exit 32; fi
                printf verified > "$2"
                """;
            List<String> command = List.of(shell.toString(), "-c", script, "probe",
                    input.toString(), output.toString(), privateData.toString(), net);
            List<String> wrapped = DecoderIsolation.wrap(command, input, output);
            ProcessBuilder builder = new ProcessBuilder(wrapped).redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.INHERIT);
            builder.environment().clear();
            Process process = builder.start();
            try {
                process.getOutputStream().close();
                if (!process.waitFor(15, TimeUnit.SECONDS) || process.exitValue() != 0)
                    throw new AssertionError("Sandbox unavailable or boundary verification failed");
            } finally { if (process.isAlive()) { process.destroyForcibly(); process.waitFor(5, TimeUnit.SECONDS); } }
            if (!Files.readString(input).equals("fixture") || !Files.readString(output).equals("verified")
                    || !Files.readString(privateData).equals("preserve"))
                throw new AssertionError("Sandbox filesystem result mismatch");
            System.out.println("Linux decoder isolation: private file hidden, input and decoder read-only, output writable, network namespace separated");
        } finally {
            // The test owns this whole synthetic tree, not a user library.
            try (var files = Files.walk(root)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
}
