// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.audio;

import java.io.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import javax.sound.sampled.*;
import javazoom.jl.decoder.*;
import org.jflac.FLACDecoder;
import org.jflac.FrameListener;
import org.jflac.frame.Frame;
import org.jflac.metadata.Metadata;
import io.github.pima95.musictoastenhanced.music.LocalTrackLibrary;

/** Bounded, serialized Java-only audio preparation; no subprocess or native decoder download. */
public final class JavaAudioDecoder {
    private static final long LIMIT = 256L * 1024 * 1024;
    private static AudioSession session;
    private static final java.util.concurrent.locks.ReentrantLock CONVERSION = new java.util.concurrent.locks.ReentrantLock(true);
    private static volatile boolean shuttingDown;
    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            shuttingDown = true;
            try {
                if (CONVERSION.tryLock(5, TimeUnit.SECONDS)) {
                    try { if (session != null) session.close(); }
                    finally { CONVERSION.unlock(); }
                }
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }, "Music Toast audio cleanup"));
    }
    private JavaAudioDecoder() {}
    private static Path sessionDirectory() throws IOException {
        if (session == null) session = new AudioSession(Path.of(System.getProperty("java.io.tmpdir")));
        return session.directory();
    }
    public static final class ConversionTimeoutException extends IOException {
        ConversionTimeoutException() { super("Media conversion deadline exceeded"); }
    }
    public static String exitDiagnostic(Throwable failure) { return "Java audio decoder or validation failed"; }
    static void checkRequest(Long deadline, BooleanSupplier cancelled) throws IOException {
        if (shuttingDown || Thread.currentThread().isInterrupted() || cancelled.getAsBoolean())
            throw new InterruptedIOException("Media preparation cancelled");
        if (deadline != null && System.nanoTime() - deadline >= 0) throw new ConversionTimeoutException();
    }
    /** Byte-preserving session snapshot, without launching a decoder. */
    public static NativeAudioFormat.Snapshot snapshotNative(LocalTrackLibrary.Source source,
                                     java.util.function.BooleanSupplier cancelled) throws IOException {
        return snapshotNative(source, null, cancelled);
    }

    public static NativeAudioFormat.Snapshot snapshotNative(LocalTrackLibrary.Source source, Long deadline,
                                     java.util.function.BooleanSupplier cancelled) throws IOException {
        String ext = source.extension();
        if (!NativeAudioFormat.supports(ext)) return null;
        boolean locked = false, success = false;
        Path path = null;
        try {
            checkRequest(deadline, cancelled);
            while (!(locked = CONVERSION.tryLock(100, TimeUnit.MILLISECONDS))) checkRequest(deadline, cancelled);
            checkRequest(deadline, cancelled);
            sessionDirectory();
            long total = 0, limit = NativeAudioFormat.limit(ext);
            session.reserve(limit, deadline, cancelled);
            path = session.create("mte-native-", "." + ext);
            try (var in = source.open(); var out = Files.newOutputStream(path)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) != -1;) {
                    checkRequest(deadline, cancelled);
                    if (n == 0 || n > limit - total) throw new IOException("Native media size or read limit");
                    total += n;
                    out.write(buffer, 0, n);
                }
            }
            var snapshot = NativeAudioFormat.inspect(path, ext, deadline, cancelled);
            checkRequest(deadline, cancelled);
            success = true;
            return snapshot;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Native audio preparation interrupted");
        } finally {
            if (locked) {
                try { if (!success) cleanup(path); }
                finally { CONVERSION.unlock(); }
            }
        }
    }

    public static Path convert(LocalTrackLibrary.Source source, Path gameDirectory) throws IOException {
        return convert(source, gameDirectory, null, () -> false);
    }

    public static Path convert(LocalTrackLibrary.Source source, Path gameDirectory, long deadline) throws IOException {
        return convert(source, gameDirectory, deadline, () -> false);
    }

    public static Path convert(LocalTrackLibrary.Source source, Path gameDirectory,
                               java.util.function.BooleanSupplier cancelled) throws IOException {
        return convert(source, gameDirectory, null, cancelled);
    }

    /** Alias for bounded mono/stereo signed 16-bit PCM. */
    public static Path convertPcm(LocalTrackLibrary.Source source, Path gameDirectory) throws IOException {
        return convert(source, gameDirectory);
    }

    public static Path convertPcm(LocalTrackLibrary.Source source, Path gameDirectory,
                                  java.util.function.BooleanSupplier cancelled) throws IOException {
        return convert(source, gameDirectory, cancelled);
    }

    private static Path convert(LocalTrackLibrary.Source source, Path gameDirectory,
                                Long deadline, java.util.function.BooleanSupplier cancelled) throws IOException {
        // Waiting for another conversion must also honor cancellation and the import deadline.
        boolean locked = false;
        try {
            checkRequest(deadline, cancelled);
            while (!(locked = CONVERSION.tryLock(100, TimeUnit.MILLISECONDS)))
                checkRequest(deadline, cancelled);
            checkRequest(deadline, cancelled);
            return convertLocked(source, gameDirectory, deadline, cancelled);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Media preparation interrupted");
        } finally { if (locked) CONVERSION.unlock(); }
    }

    private static Path convertLocked(LocalTrackLibrary.Source source, Path gameDirectory,
                                      Long requestDeadline, BooleanSupplier cancelled) throws IOException {
        long local = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
        long deadline = requestDeadline != null && requestDeadline - local < 0 ? requestDeadline : local;
        Path input = null, output = null;
        boolean success = false;
        try {
            String type = format(source.extension());
            if (type.equals("ogg")) throw new IOException("Only native Vorbis is supported");
            sessionDirectory();
            session.reserve(LIMIT * 2, deadline, cancelled);
            input = session.create("mte-input-", "." + source.extension());
            try (var in = source.open(); var out = Files.newOutputStream(input)) {
                byte[] buffer = new byte[65536]; long total = 0;
                for (int n; (n = in.read(buffer)) != -1;) {
                    checkRequest(deadline, cancelled);
                    if (n <= 0 || n > LIMIT - total) throw new IOException("Media input limit");
                    total += n; out.write(buffer, 0, n);
                }
            }
            output = session.create("mte-audio-", ".wav");
            try (var wav = new WaveWriter(output, deadline, cancelled)) {
                switch (type) {
                    case "mp3" -> decodeMp3(input, wav, deadline, cancelled);
                    case "flac" -> decodeFlac(input, wav, deadline, cancelled);
                    case "wav", "aiff" -> decodePcm(input, type, wav, deadline, cancelled);
                    default -> throw new IOException("Unsupported Java codec");
                }
                wav.finish();
            }
            NativeAudioFormat.inspect(output, "wav", deadline, cancelled);
            checkRequest(deadline, cancelled);
            success = true;
            return output;
        } catch (RuntimeException e) {
            // Do not leak library diagnostics, names or metadata from untrusted inputs.
            checkRequest(deadline, cancelled);
            throw new IOException("Invalid audio stream");
        } finally {
            cleanup(input);
            if (!success) cleanup(output);
        }
    }

    private static InputStream guarded(InputStream in, long deadline, BooleanSupplier cancelled) {
        return new FilterInputStream(in) {
            @Override public int read() throws IOException { checkRequest(deadline, cancelled); return in.read(); }
            @Override public int read(byte[] b, int off, int len) throws IOException {
                checkRequest(deadline, cancelled); return in.read(b, off, len);
            }
            @Override public long skip(long n) throws IOException { checkRequest(deadline, cancelled); return in.skip(n); }
        };
    }

    private static void decodeMp3(Path input, WaveWriter wav, long deadline, BooleanSupplier cancelled) throws IOException {
        try (var in = new BufferedInputStream(guarded(Files.newInputStream(input), deadline, cancelled))) {
            // Skip bounded ID3 metadata rather than allowing a library-controlled allocation.
            in.mark(10);
            byte[] h = in.readNBytes(10);
            if (h.length != 10) throw new IOException("Truncated MP3");
            if (h[0]=='I' && h[1]=='D' && h[2]=='3') {
                int size = 0;
                for (int i=6;i<10;i++) {
                    if ((h[i]&128)!=0) throw new IOException("Invalid MP3 metadata");
                    size = (size<<7) | h[i];
                }
                if (size > 1024*1024 || (h[3] != 3 && h[3] != 4 && h[3] != 2)) throw new IOException("MP3 metadata limit");
                in.skipNBytes(size + ((h[3]==4 && (h[5]&16)!=0) ? 10 : 0));
            } else in.reset();
            in.mark(4);
            byte[] sync = in.readNBytes(4); in.reset();
            if (sync.length != 4 || (sync[0]&255)!=255 || (sync[1]&224)!=224)
                throw new IOException("Invalid MP3 frame header");
            var bits = new Bitstream(in);
            var decoder = new Decoder();
            int frames=0;
            try {
                for (;;) {
                    checkRequest(deadline, cancelled);
                    Header frame=bits.readFrame();
                    if (frame==null) break;
                    try {
                        if (frame.layer()!=3 || ++frames>600000) throw new IOException("MP3 frame limit or unsupported layer");
                        SampleBuffer samples=(SampleBuffer)decoder.decodeFrame(frame,bits);
                        wav.format(samples.getChannelCount(),samples.getSampleFrequency());
                        short[] data=samples.getBuffer(); int n=samples.getBufferLength();
                        if (n<=0 || n>data.length || n>2304) throw new IOException("Invalid MP3 samples");
                        byte[] out=new byte[n*2];
                        for(int i=0;i<n;i++){out[i*2]=(byte)data[i];out[i*2+1]=(byte)(data[i]>>>8);}
                        wav.write(out,out.length);
                    } finally { bits.closeFrame(); }
                }
            } catch (JavaLayerException e) {
                checkRequest(deadline, cancelled); throw new IOException("Invalid MP3 stream");
            } finally { try { bits.close(); } catch (BitstreamException ignored) {} }
            checkRequest(deadline, cancelled);
            if(frames==0) throw new IOException("Empty MP3");
        }
    }

    private static void decodeFlac(Path input, WaveWriter wav, long deadline, BooleanSupplier cancelled) throws IOException {
        try (var in = new BufferedInputStream(guarded(Files.newInputStream(input), deadline, cancelled))) {
            // Strip metadata beyond STREAMINFO: artwork/comment internals are never parsed.
            byte[] prefix = in.readNBytes(42);
            if(prefix.length!=42 || prefix[0]!='f'||prefix[1]!='L'||prefix[2]!='a'||prefix[3]!='C'
                    ||(prefix[4]&127)!=0||prefix[5]!=0||prefix[6]!=0||prefix[7]!=34)
                throw new IOException("Invalid FLAC streaminfo");
            boolean last=(prefix[4]&128)!=0; prefix[4]=(byte)128;
            long metadata=0; int blocks=0;
            while(!last){
                checkRequest(deadline,cancelled);
                byte[] h=in.readNBytes(4);
                if(h.length!=4 || ++blocks>64 || (h[0]&127)==0 || (h[0]&127)==127) throw new IOException("Invalid FLAC metadata");
                int size=((h[1]&255)<<16)|((h[2]&255)<<8)|(h[3]&255);
                if((metadata+=size)>8L*1024*1024) throw new IOException("FLAC metadata limit");
                in.skipNBytes(size); last=(h[0]&128)!=0;
            }
            var decoder=new FLACDecoder(new SequenceInputStream(new ByteArrayInputStream(prefix),in));
            var info=decoder.readStreamInfo();
            int channels=info.getChannels(), rate=info.getSampleRate(), depth=info.getBitsPerSample();
            wav.format(channels,rate);
            if ((depth!=16 && depth!=24) || info.getMaxBlockSize()<16 || info.getMaxBlockSize()>65535
                    ||info.getTotalSamples()<=0||info.getTotalSamples()>(LIMIT-44)/(channels*2L))
                throw new IOException("Unsupported FLAC stream limits");
            decoder.addFrameListener(new FrameListener(){
                public void processMetadata(Metadata m){}
                public void processFrame(Frame f){}
                public void processError(String message){throw new IllegalArgumentException("Invalid FLAC frame");}
            });
            long samples=0; int frames=0;
            for(Frame f;(f=decoder.readNextFrame())!=null;){
                checkRequest(deadline,cancelled);
                int n=f.header.blockSize;
                if(++frames>600000||n<=0||n>info.getMaxBlockSize()||f.header.channels!=channels
                        ||f.header.sampleRate!=rate||f.header.bitsPerSample!=depth||n>info.getTotalSamples()-samples)
                    throw new IOException("Invalid FLAC frame bounds");
                byte[] out=new byte[n*channels*2];
                for(int i=0;i<n;i++) for(int c=0;c<channels;c++){
                    int value=decoder.getChannelData()[c].getOutput()[i] >> (depth-16);
                    int off=(i*channels+c)*2; out[off]=(byte)value; out[off+1]=(byte)(value>>>8);
                }
                wav.write(out,out.length); samples+=n;
            }
            checkRequest(deadline,cancelled);
            if(samples!=info.getTotalSamples()||decoder.getBadFrames()!=0) throw new IOException("Truncated or damaged FLAC");
        }
    }

    private static void decodePcm(Path input, String type, WaveWriter wav, long deadline, BooleanSupplier cancelled) throws IOException {
        try(var in=new BufferedInputStream(guarded(Files.newInputStream(input),deadline,cancelled))){
            in.mark(12); byte[] h=in.readNBytes(12); in.reset();
            if(h.length!=12 || (type.equals("wav") ? !(h[0]=='R'&&h[1]=='I'&&h[2]=='F'&&h[3]=='F'&&h[8]=='W'&&h[9]=='A'&&h[10]=='V'&&h[11]=='E')
                : !(h[0]=='F'&&h[1]=='O'&&h[2]=='R'&&h[3]=='M'&&h[8]=='A'&&h[9]=='I'&&h[10]=='F'&&(h[11]=='F'||h[11]=='C'))))
                throw new IOException("Invalid PCM container");
            long declared=0;
            for(int i=0;i<4;i++) declared |= (long)(h[4+i]&255) << (8*(type.equals("wav")?i:3-i));
            if(declared+8!=Files.size(input)) throw new IOException("PCM container size mismatch");
            try(var source=AudioSystem.getAudioInputStream(in)){
                AudioFormat f=source.getFormat();
                if(!f.getEncoding().equals(AudioFormat.Encoding.PCM_SIGNED)&&!f.getEncoding().equals(AudioFormat.Encoding.PCM_UNSIGNED))
                    throw new IOException("Unsupported PCM encoding");
                if(!Float.isFinite(f.getSampleRate())||f.getSampleRate()!=(int)f.getSampleRate()
                        ||f.getSampleSizeInBits()<8||f.getSampleSizeInBits()>32) throw new IOException("Unsupported PCM format");
                int rate=(int)f.getSampleRate(),channels=f.getChannels();
                wav.format(channels,rate);
                var target=new AudioFormat(AudioFormat.Encoding.PCM_SIGNED,rate,16,channels,channels*2,rate,false);
                long expected=source.getFrameLength();
                if(expected<=0 || expected>(LIMIT-44)/(channels*2L)) throw new IOException("PCM frame length limit");
                try(var pcm=AudioSystem.getAudioInputStream(target,source)){
                    byte[] data=new byte[65536]; long read=0;
                    for(int n;(n=pcm.read(data))!=-1;){
                        checkRequest(deadline,cancelled);
                        if(n<=0) throw new IOException("Invalid PCM read");
                        wav.write(data,n); read+=n;
                    }
                    if(read!=expected*channels*2L) throw new IOException("Truncated PCM data");
                }
            }catch(UnsupportedAudioFileException|IllegalArgumentException e){throw new IOException("Unsupported PCM file");}
        }
    }

    private static final class WaveWriter implements AutoCloseable {
        private final RandomAccessFile file;
        private final long deadline; private final BooleanSupplier cancelled;
        private int channels,rate; private long bytes;
        WaveWriter(Path path,long deadline,BooleanSupplier cancelled)throws IOException{
            this.deadline=deadline;this.cancelled=cancelled;file=new RandomAccessFile(path.toFile(),"rw");
            try{file.setLength(0);file.write(new byte[44]);}catch(IOException e){file.close();throw e;}
        }
        void format(int c,int r)throws IOException{
            if(c<1||c>2||r<8000||r>192000||(channels!=0&&(channels!=c||rate!=r)))throw new IOException("Unsupported or changing audio format");
            channels=c;rate=r;
        }
        void write(byte[] b,int n)throws IOException{
            checkRequest(deadline,cancelled);
            if(channels==0||n<=0||n>b.length||n%(channels*2)!=0||n>LIMIT-44-bytes
                    ||bytes+n>7200L*rate*channels*2)throw new IOException("PCM output limit");
            file.write(b,0,n);bytes+=n;
        }
        void finish()throws IOException{
            if(bytes<=0)throw new IOException("Empty audio");
            file.seek(0);file.writeBytes("RIFF");le(36+bytes,4);file.writeBytes("WAVEfmt ");le(16,4);
            le(1,2);le(channels,2);le(rate,4);le(rate*channels*2L,4);le(channels*2,2);le(16,2);
            file.writeBytes("data");le(bytes,4);
        }
        void le(long n,int length)throws IOException{for(int i=0;i<length;i++)file.write((int)(n>>>(8*i))&255);}
        public void close()throws IOException{file.close();}
    }
    private static void cleanup(Path path) {
        if (path == null) return;
        try { if (session != null) session.remove(path); }
        catch (IOException ignored) { /* residual remains registered */ }
    }
    public static String format(String extension) throws IOException {
        return switch(extension){
            case "ogg","oga" -> "ogg";
            case "wav","mp3","flac" -> extension;
            case "aif","aiff" -> "aiff";
            default -> throw new IOException("Unsupported audio format");
        };
    }
}
