// SPDX-License-Identifier: Apache-2.0
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/** Opt-in read-only repository metadata comparison. No executable downloads. */
public final class DecoderPublisherCheck {
    private static final String VERSION = "8.1.2-1.5.14";
    private static final String BASE = "https://repo.maven.apache.org/maven2/org/bytedeco/ffmpeg/" + VERSION + "/";
    private static final Pattern HASH = Pattern.compile("^([a-fA-F0-9]{64})(?:[ \\t]+[^\\r\\n]+)?$");
    private record Result(String hash, String status) {}
    static String parse(String value) {
        var matcher = HASH.matcher(value.strip());
        return matcher.matches() ? matcher.group(1).toLowerCase(Locale.ROOT) : "";
    }
    private static Result fetch(String name, String expected) {
        HttpsURLConnection connection = null;
        try {
            connection = (HttpsURLConnection) URI.create(BASE + name + ".sha256").toURL().openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            if (connection.getResponseCode() != 200) return new Result("", "UNAVAILABLE");
            try (var in = connection.getInputStream()) {
                byte[] bytes = in.readNBytes(513);
                if (bytes.length > 512) return new Result("", "INVALID_RESPONSE");
                String hash = parse(new String(bytes, StandardCharsets.US_ASCII));
                return hash.isEmpty() ? new Result("", "INVALID_RESPONSE")
                        : new Result(hash, hash.equals(expected) ? "MATCH" : "MISMATCH");
            }
        } catch (IOException e) { return new Result("", "UNAVAILABLE"); }
        finally { if (connection != null) connection.disconnect(); }
    }
    public static void main(String[] args) throws IOException {
        String example = "a".repeat(64);
        if (!parse(example.toUpperCase(Locale.ROOT) + "  sample.jar\n").equals(example)
                || !parse("not a hash").isEmpty() || !parse(example + "\n" + example).isEmpty())
            throw new AssertionError("Checksum parser regression");
        var expectedNames = List.of("windows-x86_64", "linux-x86_64", "linux-arm64", "macosx-x86_64", "macosx-arm64")
                .stream().map(p -> "ffmpeg-" + VERSION + "-" + p + ".jar").toList();
        var props = new Properties();
        try (var in = Files.newInputStream(Path.of(args[0]))) { props.load(in); }
        if (!props.stringPropertyNames().equals(Set.copyOf(expectedNames))
                || expectedNames.stream().anyMatch(n -> !props.getProperty(n).matches("[a-f0-9]{64}")))
            throw new IOException("Invalid decoder baseline");
        var rows = new ArrayList<String>();
        rows.add("archive\tbaseline_sha256\tmaven_https_sha256\tstatus");
        boolean mismatch = false, incomplete = false;
        for (String name : expectedNames) {
            String expected = props.getProperty(name);
            Result result = fetch(name, expected);
            rows.add(String.join("\t", name, expected, result.hash(), result.status()));
            System.out.println(name + ": " + result.status());
            mismatch |= result.status().equals("MISMATCH");
            incomplete |= !result.status().equals("MATCH");
        }
        Path report = Path.of(args[1]);
        Files.write(report, rows, StandardCharsets.UTF_8);
        System.out.println("Report: " + report);
        if (mismatch) throw new IOException("Checksum mismatch: review provenance; never automatically update baseline");
        if (incomplete) System.out.println("Comparison incomplete: unavailable/invalid sidecars are not verified.");
        else System.out.println("All five sidecars match. Publisher signatures and native advisory checks remain open.");
    }
}
