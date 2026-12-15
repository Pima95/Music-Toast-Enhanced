// SPDX-License-Identifier: Apache-2.0
package io.github.pima95.musictoastenhanced.music;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.KeyStore;
import java.util.List;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** Actual JSSE handshakes, loopback only; no global trust configuration changes. */
final class TlsTransportTest {
    private static final String HOST = "media.example.test";
    private static final String WRONG = "other.example.test";
    private static final char[] PASSWORD = "fixture-only-123".toCharArray();
    private TlsTransportTest() {}

    static void run() {
        Path directory = null;
        try {
            testAddresses();
            directory = Files.createTempDirectory("mte-tls-fixture-");
            Path store = directory.resolve("fixture.p12");
            generate(store);
            KeyStore keys = KeyStore.getInstance("PKCS12");
            try (var in = Files.newInputStream(store)) { keys.load(in, PASSWORD); }
            var km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            km.init(keys, PASSWORD);
            SSLContext server = SSLContext.getInstance("TLS");
            server.init(km.getKeyManagers(), null, null);

            // Trust exactly the freshly generated certificate, only in this test context.
            KeyStore trust = KeyStore.getInstance("PKCS12");
            trust.load(null, null);
            trust.setCertificateEntry("fixture", keys.getCertificate("fixture"));
            var tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tm.init(trust);
            SSLContext trusted = SSLContext.getInstance("TLS");
            trusted.init(null, tm.getTrustManagers(), null);
            SSLContext ordinary = SSLContext.getInstance("TLS");
            ordinary.init(null, null, null);
            for (String protocol : List.of("TLSv1.2", "TLSv1.3")) {
                exchange(server, trusted, HOST, protocol, true);
                exchange(server, trusted, WRONG, protocol, false);
                exchange(server, ordinary, HOST, protocol, false);
            }
            System.out.println("TLS 1.2/1.3 certificate, hostname, SNI and address policy checks passed");
        } catch (Exception e) { throw new AssertionError("TLS fixture failed", e); }
        finally {
            if (directory != null) {
                try {
                    Files.deleteIfExists(directory.resolve("fixture.p12"));
                    Files.deleteIfExists(directory);
                } catch (IOException e) { throw new AssertionError("TLS fixture cleanup failed", e); }
            }
        }
    }

    private static void generate(Path store) throws IOException, InterruptedException {
        boolean windows = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
        Path keytool = Path.of(System.getProperty("java.home"), "bin", windows ? "keytool.exe" : "keytool");
        // Ephemeral test key only. Never import into cacerts, OS stores or game settings.
        var process = new ProcessBuilder(keytool.toString(), "-genkeypair", "-alias", "fixture",
                "-keyalg", "RSA", "-keysize", "2048", "-sigalg", "SHA256withRSA",
                "-dname", "CN=" + HOST, "-ext", "SAN=dns:" + HOST, "-validity", "2",
                "-storetype", "PKCS12", "-keystore", store.toString(),
                "-storepass", new String(PASSWORD), "-keypass", new String(PASSWORD), "-noprompt")
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
            process.getOutputStream().close();
            if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new IOException("Could not generate disposable TLS fixture");
        } finally {
            if (process.isAlive()) { process.destroyForcibly(); process.waitFor(5, TimeUnit.SECONDS); }
        }
    }

    private static void exchange(SSLContext server, SSLContext client, String host,
                                 String protocol, boolean expected) throws Exception {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        try (SSLServerSocket listener = (SSLServerSocket)server.getServerSocketFactory()
                .createServerSocket(0, 1, loopback)) {
            listener.setEnabledProtocols(new String[]{protocol});
            listener.setSoTimeout(5000);
            FutureTask<Boolean> peer = new FutureTask<>(() -> {
                try (SSLSocket socket = (SSLSocket)listener.accept()) {
                    socket.setSoTimeout(5000);
                    socket.startHandshake();
                    var session = (ExtendedSSLSession)socket.getSession();
                    if (!session.getRequestedServerNames().contains(new SNIHostName(host)))
                        throw new AssertionError("Original hostname not sent as SNI");
                    int value = socket.getInputStream().read();
                    if (value == -1) return false;
                    if (value != 42) throw new AssertionError("Unexpected test payload");
                    socket.getOutputStream().write(43);
                    socket.getOutputStream().flush();
                    return true;
                } catch (SSLException | SocketException e) {
                    if (expected) throw e;
                    return false;
                }
            });
            Thread thread = new Thread(peer, "MTE loopback TLS fixture");
            thread.setDaemon(true);
            thread.start();
            try (Socket tcp = new Socket(Proxy.NO_PROXY)) {
                tcp.connect(new InetSocketAddress(loopback, listener.getLocalPort()), 3000);
                var deadline = SafeMediaUrl.armDeadline(tcp, System.nanoTime() + TimeUnit.SECONDS.toNanos(8));
                boolean accepted = false;
                try {
                    try (SSLSocket tls = SafeMediaUrl.verifiedTls(tcp, host, client.getSocketFactory())) {
                        accepted = true;
                        if (!expected) throw new AssertionError("Invalid TLS peer accepted: " + protocol);
                        if (!protocol.equals(tls.getSession().getProtocol()))
                            throw new AssertionError("Unexpected TLS version");
                        tls.getOutputStream().write(42);
                        tls.getOutputStream().flush();
                        if (tls.getInputStream().read() != 43) throw new AssertionError("TLS payload mismatch");
                    }
                } catch (SSLHandshakeException e) {
                    if (expected || accepted) throw e;
                } finally { deadline.cancel(false); }
                if (accepted != expected || peer.get(10, TimeUnit.SECONDS) != expected)
                    throw new AssertionError("TLS acceptance or payload mismatch: " + protocol);
            } finally { peer.cancel(true); }
        }
    }

    private static void testAddresses() throws IOException {
        // Byte arrays only; no DNS lookup or connection to these addresses.
        InetAddress publicIp = InetAddress.getByAddress(new byte[]{8,8,8,8});
        InetAddress local = InetAddress.getByAddress(new byte[]{127,0,0,1});
        InetAddress ipv6 = InetAddress.getByAddress(new byte[16]);
        if (!SafeMediaUrl.selectPublicAddress(new InetAddress[]{ipv6, publicIp}).equals(publicIp))
            throw new AssertionError("Public IPv4 selection failed");
        for (InetAddress[] rejected : List.of(new InetAddress[]{publicIp, local},
                new InetAddress[]{local, publicIp}, new InetAddress[]{ipv6}, new InetAddress[0])) {
            try {
                SafeMediaUrl.selectPublicAddress(rejected);
                throw new AssertionError("Unsafe DNS answer set accepted");
            } catch (IOException expected) {}
        }
    }
}
