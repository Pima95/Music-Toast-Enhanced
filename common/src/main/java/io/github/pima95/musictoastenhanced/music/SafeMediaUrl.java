// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.net.ssl.*;

/** Conservative HTTPS-only media transport. Connect to the checked IPv4 address
 * itself, retaining the original DNS name for SNI and TLS hostname verification.
 * No proxy, redirects, cookies, credentials, compression or automatic subrequests. */
public final class SafeMediaUrl {
    private SafeMediaUrl() {}
    public static final long FILE_LIMIT = 128L * 1024 * 1024;
    public static final int PLAYLIST_LIMIT = 65536;
    public static final int MAX_TRACKS = 16;
    private static final int MAX_CHUNKS = 65536;
    private static final int MAX_CHUNK_FRAMING = 8 * 1024 * 1024;
    private static final long TRANSFER_NANOS = java.util.concurrent.TimeUnit.SECONDS.toNanos(60);
    private static final Set<String> FRAMING_FIELDS = Set.of("content-length", "transfer-encoding", "content-type", "content-encoding");
    private static final java.util.concurrent.ScheduledThreadPoolExecutor DEADLINES = deadlineExecutor();

    private static java.util.concurrent.ScheduledThreadPoolExecutor deadlineExecutor() {
        var executor = new java.util.concurrent.ScheduledThreadPoolExecutor(1, task -> {
            var thread = new Thread(task, "Music Toast HTTPS deadlines");
            thread.setDaemon(true);
            return thread;
        });
        executor.setRemoveOnCancelPolicy(true);
        return executor;
    }

    /** Close the underlying socket even during a blocking TLS handshake/read/write. */
    static java.util.concurrent.ScheduledFuture<?> armDeadline(Socket socket, long deadline) {
        return DEADLINES.schedule(() -> {
            try { socket.close(); } catch (IOException ignored) { }
        }, Math.max(0, deadline - System.nanoTime()), java.util.concurrent.TimeUnit.NANOSECONDS);
    }

    public static URI parse(String text) throws IOException {
        try {
            if (text == null || text.length() > 2048) throw new IOException("Invalid URL length");
            URI uri = URI.create(text.strip());
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null
                    || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)
                    || !host.matches("(?i)[a-z0-9][a-z0-9.-]{0,251}[a-z0-9]")
                    || !host.contains(".") || host.matches("[0-9.]+"))
                throw new IOException("Only direct public HTTPS URLs on port 443 are accepted");
            String h = host.toLowerCase(Locale.ROOT);
            if (h.endsWith(".local") || h.endsWith(".localhost") || h.endsWith(".internal")
                    || h.endsWith(".home.arpa") || h.endsWith(".onion"))
                throw new IOException("Non-public host");
            String ext = extension(uri);
            if (!LocalTrackLibrary.supportsExtension(ext) && !ext.equals("m3u") && !ext.equals("m3u8"))
                throw new IOException("URL must end in a supported media or static playlist extension");
            return uri;
        } catch (IllegalArgumentException ex) { throw new IOException("Invalid HTTPS URL"); }
    }

    public static String extension(URI uri) {
        String path = uri.getPath();
        int dot = path.lastIndexOf('.');
        return dot > path.lastIndexOf('/') ? path.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    public static boolean playlist(URI uri) {
        return Set.of("m3u", "m3u8").contains(extension(uri));
    }

    /** Deliberately IPv4 only; reject special-use, private, loopback and non-unicast ranges. */
    public static boolean publicAddress(InetAddress address) {
        if (!(address instanceof Inet4Address) || address.isAnyLocalAddress() || address.isLoopbackAddress()
                || address.isLinkLocalAddress() || address.isSiteLocalAddress() || address.isMulticastAddress()) return false;
        byte[] raw = address.getAddress();
        int a = raw[0] & 255, b = raw[1] & 255, c = raw[2] & 255;
        return a > 0 && a < 224 && a != 10 && a != 127
                && !(a == 100 && b >= 64 && b <= 127)
                && !(a == 169 && b == 254) && !(a == 172 && b >= 16 && b <= 31)
                && !(a == 192 && (b == 0 || b == 168 || (b == 88 && c == 99)))
                && !(a == 198 && (b == 18 || b == 19 || (b == 51 && c == 100)))
                && !(a == 203 && b == 0 && c == 113);
    }

    public static List<URI> parsePlaylist(URI base, byte[] bytes) throws IOException {
        if (bytes.length > PLAYLIST_LIMIT) throw new IOException("Playlist too large");
        // Reject malformed byte sequences rather than silently replacing them in URLs.
        String text = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        var urls = new LinkedHashSet<URI>();
        for (String line : text.split("\\R")) {
            line = line.strip();
            if (line.startsWith("\uFEFF")) line = line.substring(1).strip();
            if (line.isEmpty()) continue;
            // HLS is a streaming manifest, not a list of independent tracks.
            if (line.toUpperCase(Locale.ROOT).startsWith("#EXT-X-")) throw new IOException("HLS is not supported");
            if (line.startsWith("#")) continue;
            URI uri = parse(line); // absolute HTTPS only; never resolve local or relative paths
            if (playlist(uri)) throw new IOException("Nested playlists are not supported");
            urls.add(uri);
            if (urls.size() > MAX_TRACKS) throw new IOException("Playlist exceeds 16 tracks");
        }
        if (urls.isEmpty()) throw new IOException("Empty playlist");
        return List.copyOf(urls);
    }

    public static final class HttpStatusException extends IOException {
        private final int status;
        HttpStatusException(int status) { super("HTTP " + status); this.status = status; }
        public int status() { return status; }
    }

    private static String line(InputStream in, int max, long deadline) throws IOException {
        var bytes = new ByteArrayOutputStream();
        while (bytes.size() <= max) {
            checkTime(deadline);
            int next = in.read();
            if (next == -1) throw new EOFException("Incomplete HTTP response");
            if (next == '\r') {
                if (in.read() != '\n') throw new IOException("Malformed HTTP line");
                return bytes.toString(StandardCharsets.ISO_8859_1);
            }
            if ((next < 32 && next != 9) || next == 127) throw new IOException("Malformed HTTP header");
            bytes.write(next);
        }
        throw new IOException("HTTP header too large");
    }

    private static void checkTime(long deadline) throws IOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Media download interrupted");
        if (System.nanoTime() - deadline >= 0) throw new SocketTimeoutException("Media download timed out");
    }

    private static long copy(InputStream in, OutputStream out, long count, long deadline, byte[] buffer) throws IOException {
        long left = count;
        while (left > 0) {
            checkTime(deadline);
            int n = in.read(buffer, 0, (int)Math.min(buffer.length, left));
            if (n < 0) throw new EOFException("Truncated media response");
            if (n == 0) throw new IOException("Media stream made no progress");
            out.write(buffer, 0, n);
            left -= n;
        }
        return count;
    }

    /** Exactly one validated HTTP/1.1 GET with bounded framing and a finite read deadline. */
    public static long download(URI uri, OutputStream output, long limit) throws IOException {
        return download(uri, output, limit, System.nanoTime() + TRANSFER_NANOS);
    }

    static long transferDeadline(long now, long importDeadline) {
        return now + Math.min(TRANSFER_NANOS, Math.max(0, importDeadline - now));
    }

    static long download(URI uri, OutputStream output, long limit, long importDeadline) throws IOException {
        uri = parse(uri.toASCIIString());
        if (limit <= 0 || limit > FILE_LIMIT) throw new IOException("Download quota exceeded");
        long deadline = transferDeadline(System.nanoTime(), importDeadline);
        checkTime(deadline);
        InetAddress chosen = selectPublicAddress(InetAddress.getAllByName(uri.getHost()));
        checkTime(deadline);
        try (Socket tcp = new Socket(Proxy.NO_PROXY)) {
            var watchdog = armDeadline(tcp, deadline);
            try {
            tcp.connect(new InetSocketAddress(chosen, 443), 10000);
            if (!chosen.equals(tcp.getInetAddress()) || tcp.getPort() != 443)
                throw new IOException("Unexpected TCP peer");
            tcp.setSoTimeout(10000);
            var factory = (SSLSocketFactory)SSLSocketFactory.getDefault();
            try (SSLSocket tls = verifiedTls(tcp, uri.getHost(), factory)) {
                URI ascii = URI.create(uri.toASCIIString());
                String target = ascii.getRawPath();
                if (target == null || target.isEmpty()) target = "/";
                if (ascii.getRawQuery() != null) target += "?" + ascii.getRawQuery();
                if (!target.startsWith("/") || target.startsWith("//")) throw new IOException("Invalid request path");
                String request = "GET " + target + " HTTP/1.1\r\nHost: " + uri.getHost()
                        + "\r\nUser-Agent: MusicToastEnhanced/0.6 (https://github.com/Pima95/Music-Toast-Enhanced; explicit media import)"
                        + "\r\nAccept: */*\r\nAccept-Encoding: identity\r\nConnection: close\r\n\r\n";
                tls.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
                tls.getOutputStream().flush();
                try (var in = new BufferedInputStream(tls.getInputStream())) {
                    long count = readResponse(uri, in, output, limit, deadline);
                    checkTime(deadline);
                    return count;
                }
            }
            } finally { watchdog.cancel(false); }
        } catch (IOException e) {
            // Deadline watchdog closes the socket, which can surface as SocketException or SSLException.
            if (System.nanoTime() - deadline >= 0 && !(e instanceof SocketTimeoutException)) {
                var timeout = new SocketTimeoutException("Media download timed out");
                timeout.initCause(e);
                throw timeout;
            }
            throw e;
        }
    }

    // Resolve once, reject any forbidden IPv4 answer, never fall back to another address family.
    static InetAddress selectPublicAddress(InetAddress[] addresses) throws IOException {
        InetAddress chosen = null;
        for (InetAddress a : addresses) {
            if (a instanceof Inet4Address) {
                if (!publicAddress(a)) throw new IOException("Private or reserved destination blocked");
                if (chosen == null) chosen = a;
            }
        }
        if (chosen == null) throw new IOException("No public IPv4 address");
        return chosen;
    }

    /** Authenticate the original DNS name over an already connected socket.
     * Production supplies only the standard JSSE factory after public-peer validation.
     * Package-local tests use an isolated trust store and a loopback socket. */
    static SSLSocket verifiedTls(Socket tcp, String host, SSLSocketFactory factory) throws IOException {
        SSLSocket tls = (SSLSocket)factory.createSocket(tcp, host, tcp.getPort(), true);
        try {
            SSLParameters params = tls.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            params.setServerNames(List.of(new SNIHostName(host)));
            params.setProtocols(new String[]{"TLSv1.3", "TLSv1.2"});
            tls.setSSLParameters(params);
            tls.setSoTimeout(10000);
            tls.startHandshake();
            return tls;
        } catch (IOException | RuntimeException e) {
            try { tls.close(); } catch (IOException close) { e.addSuppressed(close); }
            throw e;
        }
    }

    // Package-private for deterministic tests without an external server.
    static long readResponse(URI uri, InputStream in, OutputStream output, long limit, long deadline) throws IOException {
        String status = line(in, 1024, deadline);
        if (!status.matches("HTTP/1\\.[01] [1-5][0-9]{2}(?: .*)?"))
            throw new IOException("Malformed HTTP status");
        int statusCode = Integer.parseInt(status.substring(9, 12));
        if (statusCode != 200) throw new HttpStatusException(statusCode);
        Map<String,String> headers = new HashMap<>();
        int headerBytes = 0;
        while (true) {
            String header = line(in, 4096, deadline);
            headerBytes += header.length() + 2;
            if (headerBytes > 16384) throw new IOException("HTTP headers too large");
            if (header.isEmpty()) break;
            int colon = header.indexOf(':');
            if (colon < 1) throw new IOException("Malformed HTTP header");
            String key = header.substring(0, colon).toLowerCase(Locale.ROOT);
            if (!key.matches("[a-z0-9-]+")) throw new IOException("Malformed HTTP header name");
            String value = header.substring(colon + 1).strip();
            if (headers.putIfAbsent(key, value) != null
                    && FRAMING_FIELDS.contains(key))
                throw new IOException("Ambiguous HTTP response");
        }
        String type = headers.getOrDefault("content-type", "").toLowerCase(Locale.ROOT).split(";",2)[0].strip();
        if (playlist(uri) ? !Set.of("text/plain","application/octet-stream","audio/x-mpegurl",
                "application/x-mpegurl","application/vnd.apple.mpegurl","audio/mpegurl").contains(type)
                : !(type.startsWith("audio/") || type.startsWith("video/")
                || Set.of("application/ogg","application/octet-stream").contains(type)))
            throw new IOException("Unexpected media content type");
        if (!"identity".equalsIgnoreCase(headers.getOrDefault("content-encoding","identity")))
            throw new IOException("Compressed HTTP response rejected");
        String transfer = headers.get("transfer-encoding");
        String length = headers.get("content-length");
        if (transfer != null) {
            if (status.startsWith("HTTP/1.0") || length != null || !"chunked".equalsIgnoreCase(transfer))
                throw new IOException("Unsupported HTTP framing");
            long total = 0;
            int chunks = 0;
            int framing = 0;
            // Reuse a single body buffer instead of allocating 16 KiB for every chunk.
            byte[] buffer = new byte[16384];
            while (true) {
                if (++chunks > MAX_CHUNKS + 1) throw new IOException("Too many HTTP chunks");
                String size = line(in, 1024, deadline);
                framing += size.length() + 2;
                if (framing > MAX_CHUNK_FRAMING) throw new IOException("HTTP chunk framing too large");
                // Extensions are opaque and bounded by line(); never interpreted.
                String digits = size.split(";", 2)[0].strip();
                if (!digits.matches("[0-9a-fA-F]{1,8}")) throw new IOException("Invalid HTTP chunk");
                long n = Long.parseLong(digits, 16);
                if (n == 0) {
                    int trailerBytes = 0;
                    while (true) {
                        String trailer = line(in, 4096, deadline);
                        trailerBytes += trailer.length() + 2;
                        if (trailerBytes > 8192) throw new IOException("HTTP trailers too large");
                        if (trailer.isEmpty()) break;
                        int colon = trailer.indexOf(':');
                        if (colon < 1) throw new IOException("Malformed HTTP trailer");
                        String key = trailer.substring(0, colon).toLowerCase(Locale.ROOT);
                        if (!key.matches("[a-z0-9-]+") || FRAMING_FIELDS.contains(key))
                            throw new IOException("Invalid HTTP trailer field");
                    }
                    if (total == 0) throw new IOException("Empty media response");
                    return total;
                }
                if (chunks > MAX_CHUNKS) throw new IOException("Too many HTTP chunks");
                if (n > limit - total) throw new IOException("Download size limit exceeded");
                total += copy(in, output, n, deadline, buffer);
                if (!line(in, 0, deadline).isEmpty()) throw new IOException("Invalid chunk terminator");
            }
        }
        if (length == null) {
            // HTTP/1.x permits connection-close framing. Keep the same byte and
            // time limits, and never publish an empty or undecodable result.
            long total = 0;
            byte[] buffer = new byte[16384];
            while (true) {
                checkTime(deadline);
                int n = in.read(buffer);
                if (n < 0) break;
                if (n == 0) throw new IOException("Media stream made no progress");
                if (n > limit - total) throw new IOException("Download size limit exceeded");
                output.write(buffer, 0, n);
                total += n;
            }
            if (total == 0) throw new IOException("Empty media response");
            return total;
        }
        if (!length.matches("[0-9]{1,10}")) throw new IOException("Invalid content length");
        long n = Long.parseLong(length);
        if (n <= 0 || n > limit) throw new IOException("Download size limit exceeded");
        return copy(in, output, n, deadline, new byte[16384]);
    }
}
