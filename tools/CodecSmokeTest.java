// SPDX-License-Identifier: Apache-2.0
import io.github.pima95.musictoastenhanced.audio.FfmpegDecoder;
import io.github.pima95.musictoastenhanced.audio.BundledFfmpeg;
import io.github.pima95.musictoastenhanced.audio.OggVorbisDuration;
import io.github.pima95.musictoastenhanced.music.LocalTrackLibrary;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Standalone real-media regression, not a catalog-only mock. Requires FFmpeg on PATH. */
public class CodecSmokeTest {
    // Original synthetic tone; no MP3 encoder needed on the test host.
    private static final String MP3_FIXTURE = "SUQzBAAAAAAAIlRTU0UAAAAOAAADTGF2ZjYxLjcuMTAzAAAAAAAAAAAAAAD/4xjEAArwBtW5QQAC/0dw22AGD4Pg+9QIAgcg+D5/E4Pg+iCBxEHwffgg67/DHAb9IY5d/OdPu6UmhzhZxDf8ZUQlHKELf4P/4xjEDxCZQpABlFAAbwfqB7kAGXEScA+JgOZHWB3qYe+AaAJAKisIoLr/8hHoqkQ+Hxpv//kKA0JQkDX/iU6DSv//////////4xjEBw5opjwB3gAA//////jSIRgDgBJJBcAowKwXjB/BqMIcUoxC6XDG+E2MNsFowPQPgUBeIQAwMAqhJbTt0//++BKlUCD/4xjECA2opiwAVrxgKYkUZ9AbJyeX0YgA25x36Hmn4KmYaoLxglALlADyBEGgAIBUvrH////f5T///1r/X/98YwMhgQAB1wX/4xjEDA7opiwAp7CAggGnIgeakYjIqpzkUymryIeYeQKxgygWmBgBEbpGM5fxSvH//9n+/0////////9F///5OxVA4DBJhA3/4xjECw1opjAABv5EmAoQInQCEYGBLISRgIoN0SARIMAODAAwBUIACyIAQQJrhv/////6P///Uv/n/AK8i+oFAGPGGiLnRcH/4xjEEAw4pjQABrxEhsBzm9i5yaJAV5hagRBAPoYBGgjR2UpZFh/////////X/+f8MMrUAcdOQwDQGTA6BWMLUV82mKozOtH/4xjEGgxQpjQAB7BIFTCcBUMD0CcwHAFjMYDDTAYfj/////rV/0//wmaagsBgUwgXMLNjFoMwSx2jMU4aMa8XIwMgbwKBQIz/4xjEIwwopjQAPvxgAdM8eABTOZrf/////1L///glbSDJboxoQ0gU6pIw5gZTghOJNIgEUFDDCwSBgLgAhUAVDxbLCtf/////4xjELQxopjQABrxE+v///13/7/xhnali3iEAIAgTmBMDcYRY0pqlZMmXiKWYPQMxgXgWmAwAsZiA46VjE7P////+pf9P/8D/4xjENgxgpjQAB7BIJiKAYwQExxcyrI13cwgxsjTmz8MrUVIwZgYzAXAeRBXshSmswW2q+B6jiLqNwOAOGgQQgKsw5gODgvL/4xjEPwqIpjQALrxgXjSQAuMMUAcwSgBDAdALAoA4iAAWWwjX////d6L/5/yx11uJrCEMMpzEajBHGVMyDC8xuRPzBABgMBf/4xjETwwwpjQAAfxAAnMAoA4DAACQAakG3vX///hpcpdYwAEyBUzqo32UwrxcjZMswM4ESAwjATzArASQNXkiqoMw23////3/4xjEWQropjgABrxEyvhdmCi7CkggcBQYIID5hfBWG2+swZ6QQxhRgRmB4AcYC4BYBAFLqK3twyr/7/yBqaQIOBjAxYKIJBP/4xjEaAtYpjQABrxEhgCIReYL8hCmBng3JgDAEUYASAdmAFADAGADBoATRYW/e///Z//X///6qv/v+3JCaCRRjCJpkpwXR/v/4xjEdQqgpjgAAfxA2Yn42R1vZ3GwqKcYhALZgxgHBwHgwAQFABy6yNtv/o//9TvV///6///v/9H/X//CWmgXnYAguYEADxj/4xjEhQ5QpjAABv5EL4NJiDDLHJ/hwalQoRhygzmC8BkYGIEpvmZjF305LX/T/t/q+v//7///av/n/IW2RxBQMYOKGCG5hMP/4xjEhg74pigABrxEGBMPKY+vNJiFC+mAmDkQAWgwAovwUADJ4tCvf/////////////pq///+KTAJAGGMgMAgDAMEIGwAQYD/4xjEhQ5opiwAV7BkGKAeAGSQ+QHnB2AHH0sIGG0IIAwQgMDQAgDACB6IgmGR1wUECACEF/////ZDC34g7////vG/XQ3isfz/4xjEhg2QpjQABvxEQNXNl+ZsDNcgU10HC6hm6IEHf9O2BzAeAKOMGHMEb/2/l8lB7mZcL6Zc/8LgmJAuK//iwuKiwuK//4T/4xjEig14pjwBVgAAhKKhISsCX//5VgSKqrLl31rh0ZRNLvrWAlCVEdH11rqYBQARNTGR97JiYnsJJEkmxW9lb7K11jEWCm//4xjEjxgJOpTxm2gAxcRX+bFqTEFNRTMuMTAwqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqr/4xjEaQzQxmgBzBgBqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqo=";

    public static void main(String[] args) throws Exception {
        Path game = Files.createTempDirectory("mte-codecs");
        try {
            Path root = LocalTrackLibrary.directory(game);
            String executable = FfmpegDecoder.executable(game);
            if (Boolean.getBoolean("musictoastenhanced.requireBundled") && !BundledFfmpeg.owns(executable))
                throw new AssertionError("System decoder used instead of packaged decoder");
            System.out.println("Codec backend: " + (BundledFfmpeg.owns(executable) ? "bundled " + BundledFfmpeg.platform() : "external"));
            for (String extension : List.of("mp3", "mp4", "mov")) {
                Path media = root.resolve("Test file " + extension + "." + extension);
                if (extension.equals("mp3")) {
                    Files.write(media, Base64.getDecoder().decode(MP3_FIXTURE));
                } else {
                    var builder = new ProcessBuilder(executable, "-nostdin", "-loglevel", "error", "-y",
                            "-f", "lavfi", "-i", "sine=frequency=440:duration=1.5", "-c:a", "aac", media.toString());
                    BundledFfmpeg.configure(builder, executable);
                    var process = builder.inheritIO().start();
                    if (process.waitFor() != 0) throw new AssertionError("Fixture generation failed: " + extension);
                }
                verify(new LocalTrackLibrary.Source(media, null), game);
                if (extension.equals("mov")) {
                    Path archive = root.resolve("Album.zip");
                    try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
                        zip.putNextEntry(new ZipEntry("Music/test.mov"));
                        Files.copy(media, zip);
                        zip.closeEntry();
                    }
                    verify(new LocalTrackLibrary.Source(archive, "Music/test.mov"), game);
                }
            }
            System.out.println("MP3, MP4, MOV and ZIP MOV conversion passed");
        } finally {
            try (var files = Files.walk(game)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }
        }
    }
    private static void verify(LocalTrackLibrary.Source source, Path game) throws Exception {
        Path converted = FfmpegDecoder.convert(source, game);
        try (var in = Files.newInputStream(converted)) {
            double duration = OggVorbisDuration.read(in);
            if (!Double.isFinite(duration) || duration < 1.3 || duration > 2.0)
                throw new AssertionError("Bad Vorbis duration: " + source.name() + " = " + duration);
            System.out.println(source.name() + ": Vorbis, " + duration + "s");
        } finally { Files.deleteIfExists(converted); }
    }
}
