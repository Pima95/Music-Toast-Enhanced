// SPDX-License-Identifier: Apache-2.0
import io.github.pima95.musictoastenhanced.audio.BundledFfmpeg;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeoutException;
import javax.sound.sampled.AudioSystem;

/** Experimental decoder allowlist, deliberately NOT enabled in gameplay.
 * Use only trusted generated media with the exact packaged executable. */
public final class DecoderPolicyTest {
    private static final String AUDIO = "aac,aac_fixed,mp3,mp3float,flac,opus,vorbis,alac,"
            + "wmav1,wmav2,wmapro,wmalossless,pcm_s16le,pcm_s16be,pcm_s24le,pcm_s24be,"
            + "pcm_s32le,pcm_s32be,pcm_u8,pcm_s8,pcm_f32le,pcm_f32be,pcm_f64le,pcm_f64be,pcm_alaw,pcm_mulaw";
    private record Fixture(String extension, String encoder, String demuxer) {}
    private record Result(int status, String diagnostics) {}
    public static void main(String[] args) throws Exception {
        Path exe = BundledFfmpeg.resolve();
        if (exe == null || !BundledFfmpeg.owns(exe.toString()))
            throw new AssertionError("Verified bundled decoder required");
        Path root = Files.createTempDirectory("mte-decoder-policy-").toRealPath();
        try {
            int passed = 0;
            for (Fixture f : List.of(new Fixture("mp3","libmp3lame","mp3"),
                    new Fixture("aac","aac","aac"), new Fixture("m4a","alac","mov"),
                    new Fixture("flac","flac","flac"), new Fixture("opus","libopus","ogg"),
                    new Fixture("wav","pcm_s16le","wav"), new Fixture("aiff","pcm_s16be","aiff"),
                    new Fixture("wma","wmav2","asf"), new Fixture("mka","aac","matroska"))) {
                Path input = root.resolve("input." + f.extension());
                generate(exe, root, input, f.encoder());
                Path output = root.resolve("output-" + f.extension() + ".wav");
                success(convert(exe, root, input, output, f.demuxer(), AUDIO), f.extension());
                verify(output, 0.5);
                passed++;
            }
            Path mixed = root.resolve("mixed.mp4");
            success(run(exe, root, mixed, List.of("-f","lavfi","-i","testsrc2=size=32x32:rate=5:duration=1",
                    "-f","lavfi","-i","sine=frequency=440:duration=1","-c:v","mpeg4","-threads","1",
                    "-c:a","aac","-shortest","-fs","1048576",mixed.toString())), "generate mixed MP4");
            Path mixedOut = root.resolve("mixed.wav");
            Result mixedResult = convert(exe, root, mixed, mixedOut, "mov", AUDIO);
            success(mixedResult, "mixed video/audio MP4");
            verify(mixedOut, 1.0);
            System.out.println("Mixed video/audio MP4 passed; video decoder rejection observed during probing="
                    + mixedResult.diagnostics().contains("not on whitelist"));

            // Benign, supported audio outside the candidate list. Same file and
            // same arguments, differing only in the codec whitelist. This
            // distinguishes policy refusal from invalid input or missing codec.
            Path excluded = root.resolve("excluded.wav");
            generate(exe, root, excluded, "adpcm_ima_wav");
            Path control = root.resolve("control.wav");
            success(convert(exe, root, excluded, control, "wav", null), "excluded codec ordinary control");
            verify(control, 0.5);
            Path denied = root.resolve("denied.wav");
            Result rejection = convert(exe, root, excluded, denied, "wav", AUDIO);
            if (rejection.status() == 0 || !rejection.diagnostics().contains("not on whitelist")
                    || !rejection.diagnostics().contains("adpcm_ima_wav")
                    || (Files.exists(denied) && Files.size(denied) > 44))
                throw new AssertionError("Expected explicit excluded audio decoder refusal: " + rejection);
            Path recovery = root.resolve("recovery.wav");
            success(convert(exe, root, excluded, recovery, "wav", null), "ordinary recovery control");
            verify(recovery, 0.5);
            System.out.println("Candidate audio decoder allowlist: " + passed + " audio fixtures, mixed MP4, explicit ADPCM refusal and positive controls passed; NOT enabled in runtime");
        } finally {
            // All paths here were created by the synthetic test in a new private
            // directory. Do not follow symbolic links or sweep any other root.
            try (var stream = Files.list(root)) {
                for (Path file : stream.toList()) Files.delete(file);
            }
            Files.delete(root);
        }
    }
    private static void generate(Path exe, Path root, Path output, String codec) throws Exception {
        success(run(exe, root, output, List.of("-f","lavfi","-i","sine=frequency=440:duration=0.5",
                "-c:a",codec,"-threads","1","-fs","1048576",output.toString())), "generate " + codec);
    }
    private static Result convert(Path exe, Path root, Path input, Path output, String format, String allowed) throws Exception {
        var command = new ArrayList<>(List.of("-max_alloc","67108864","-hwaccel","none","-threads","1",
                "-probesize","8388608","-analyzeduration","10000000","-protocol_whitelist","file",
                "-format_whitelist",format,"-f",format));
        if (allowed != null) command.addAll(List.of("-codec_whitelist",allowed));
        if (format.equals("mov")) command.addAll(List.of("-enable_drefs","0","-use_absolute_path","0"));
        command.addAll(List.of("-i",input.toString(),"-map","0:a:0","-vn","-sn","-dn","-map_metadata","-1",
                "-map_chapters","-1","-ac","2","-ar","44100","-t","2","-c:a","pcm_s16le","-threads","1",
                "-f","wav","-fs","1048576",output.toString()));
        return run(exe, root, output, command);
    }
    private static Result run(Path exe, Path root, Path output, List<String> options) throws Exception {
        var args = new ArrayList<>(List.of(exe.toString(),"-nostdin","-loglevel","error","-y"));
        args.addAll(options);
        // Drain bounded output through a pipe instead of a redirected file.
        // On Windows a temporary diagnostics file can remain locked after the
        // process exits. No diagnostic file or cleanup retry is required here.
        var builder = new ProcessBuilder(args).redirectErrorStream(true);
        BundledFfmpeg.configure(builder, exe.toString(), root);
        Process process = builder.start();
        try {
            process.getOutputStream().close();
            var reader = new FutureTask<byte[]>(() -> {
                try (var in = process.getInputStream()) { return in.readNBytes(65537); }
            });
            Thread thread = new Thread(reader, "Decoder policy test output");
            thread.setDaemon(true);
            thread.start();
            long start = System.nanoTime();
            while (!process.waitFor(50, TimeUnit.MILLISECONDS)) {
                if (System.nanoTime()-start >= TimeUnit.SECONDS.toNanos(20)
                        || (reader.isDone() && reader.get().length > 65536)
                        || (Files.exists(output) && Files.size(output) > 1048576))
                    throw new AssertionError("Synthetic decoder test resource limit");
            }
            byte[] data;
            try { data = reader.get(5, TimeUnit.SECONDS); }
            catch (TimeoutException e) { throw new AssertionError("Synthetic decoder test output reader timed out"); }
            if (data.length > 65536 || (Files.exists(output) && Files.size(output)>1048576))
                throw new AssertionError("Synthetic decoder test output limit");
            return new Result(process.exitValue(), new String(data, java.nio.charset.StandardCharsets.UTF_8));
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                if (!process.waitFor(5, TimeUnit.SECONDS)) throw new AssertionError("Fixture process still alive");
            }
            process.getInputStream().close();
        }
    }

    private static void success(Result result, String stage) {
        if (result.status()!=0) throw new AssertionError(stage+": "+result);
    }
    private static void verify(Path output, double expected) throws Exception {
        try (var stream = AudioSystem.getAudioInputStream(output.toFile())) {
            var f=stream.getFormat();
            double duration=stream.getFrameLength()/(double)f.getFrameRate();
            if (!javax.sound.sampled.AudioFormat.Encoding.PCM_SIGNED.equals(f.getEncoding())
                    || f.getChannels()!=2 || f.getSampleRate()!=44100 || f.getSampleSizeInBits()!=16
                    || !Double.isFinite(duration) || Math.abs(duration-expected)>0.20
                    || stream.readNBytes(4096).length!=4096)
                throw new AssertionError("Unexpected synthetic PCM format or duration: "+output);
        }
    }
}
