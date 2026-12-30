package com.hsp.common.testsupport;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

/**
 * TEST ONLY. The proxy of a server: a container with the real {@code infra/server/Caddyfile} (B-004, ADR-019) in front of a port of this computer, with a certificate of
 * its own local authority. And a small client that sends exactly the bytes of a test, which an HTTP library would correct.
 */
public final class TestProxy extends GenericContainer<TestProxy> {

    public static final String WEB_HOST = "app.hsp-servertest.localhost";
    public static final String API_HOST = "api.hsp-servertest.localhost";
    public static final String WEB_ORIGIN = "https://" + WEB_HOST;
    /** This computer, seen from a container. */
    private static final String HOST = "host.docker.internal";
    /** The names of the API with their own number of places in the Caddyfile. */
    private static final String FILES = "api-files";
    private static final String DOWNLOADS = "api-downloads";

    private SSLContext tls;

    public record Answer(int status, List<String> headers, String body) {

        /** All values of this header. */
        public List<String> header(String name) {
            String prefix = name.toLowerCase(Locale.ROOT) + ":";
            return headers.stream().filter(h -> h.toLowerCase(Locale.ROOT).startsWith(prefix)).map(h -> h.substring(prefix.length()).strip()).toList();
        }
    }

    /** @param upstreamPort the port of the API and of the web app on this computer */
    public TestProxy(int upstreamPort) {
        super(TestImages.PROXY);
        withCopyFileToContainer(MountableFile.forHostPath(Path.of("..", "infra", "server", "Caddyfile")), "/etc/caddy/Caddyfile");
        List.of(HOST, FILES, DOWNLOADS).forEach(name -> withExtraHost(name, "host-gateway"));
        withEnv("HSP_WEB_HOST", WEB_HOST);
        withEnv("HSP_API_HOST", API_HOST);
        withEnv("HSP_WEB_ORIGIN", WEB_ORIGIN);
        withEnv("HSP_TLS", "internal");
        withEnv("HSP_API_UPSTREAM", HOST + ":" + upstreamPort);
        withEnv("HSP_API_FILES_UPSTREAM", FILES + ":" + upstreamPort);
        withEnv("HSP_API_DOWNLOADS_UPSTREAM", DOWNLOADS + ":" + upstreamPort);
        withEnv("HSP_WEB_UPSTREAM", HOST + ":" + upstreamPort);
        withExposedPorts(80, 443);
        waitingFor(Wait.forLogMessage(".*certificate obtained successfully.*", 2).withStartupTimeout(Duration.ofSeconds(60)));
    }

    /** The address in the network of the containers. */
    public String address() {
        return getContainerInfo().getNetworkSettings().getNetworks().values().iterator().next().getIpAddress();
    }

    /** The address by which this proxy sees a caller on this computer. */
    public String gateway() {
        return getContainerInfo().getNetworkSettings().getNetworks().values().iterator().next().getGateway();
    }

    /** One request over TLS to a host of the proxy; the certificate is checked against the authority of this proxy. */
    public Answer tls(String host, String head, byte[] body) throws Exception {
        try (Socket socket = open(host)) {
            return exchange(socket, host, head, body);
        }
    }

    /** A connection over TLS that stays open; {@link #send} and {@link #read} use it step by step. */
    public Socket open(String host) throws Exception {
        SSLSocket socket = (SSLSocket) context().getSocketFactory().createSocket(connect(getMappedPort(443)), host, 443, true);
        SSLParameters parameters = socket.getSSLParameters();
        parameters.setServerNames(List.of(new SNIHostName(host)));
        parameters.setEndpointIdentificationAlgorithm("HTTPS");
        socket.setSSLParameters(parameters);
        return socket;
    }

    /** One request to the port for plain HTTP. */
    public Answer plain(String host, String head, byte[] body) throws Exception {
        try (Socket socket = connect(getMappedPort(80))) {
            return exchange(socket, host, head, body);
        }
    }

    private Socket connect(int port) throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(getHost(), port), 5_000);
        return socket;
    }

    /** @param head the first line and any headers, lines divided by \n; Host and Connection are added */
    public static Answer exchange(Socket socket, String host, String head, byte[] body) throws IOException {
        send(socket, host, head, body);
        return read(socket);
    }

    /** The head and the first bytes of the body, which may be fewer than the head says. */
    public static void send(Socket socket, String host, String head, byte[] body) throws IOException {
        socket.setSoTimeout(30_000);
        String[] lines = head.strip().split("\n");
        StringBuilder text = new StringBuilder(lines[0] + " HTTP/1.1\r\nHost: " + host + "\r\n");
        boolean connection = false;
        for (int i = 1; i < lines.length; i++) {
            text.append(lines[i]).append("\r\n");
            connection |= lines[i].toLowerCase(Locale.ROOT).startsWith("connection:");
        }
        text.append(connection ? "\r\n" : "Connection: close\r\n\r\n");
        socket.getOutputStream().write(text.toString().getBytes(StandardCharsets.ISO_8859_1));
        socket.getOutputStream().write(body);
        socket.getOutputStream().flush();
    }

    public static Answer read(Socket socket) throws IOException {
        InputStream in = socket.getInputStream();
        String status = line(in);
        List<String> headers = new java.util.ArrayList<>();
        for (String l = line(in); !l.isEmpty(); l = line(in)) {
            headers.add(l);
        }
        Answer head = new Answer(Integer.parseInt(status.split(" ")[1]), headers, "");
        byte[] body;
        if (!head.header("Transfer-Encoding").isEmpty()) {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            for (int size = Integer.parseInt(line(in), 16); size > 0; size = Integer.parseInt(line(in), 16)) {
                all.write(in.readNBytes(size));
                line(in);
            }
            body = all.toByteArray();
        } else {
            body = in.readNBytes(head.header("Content-Length").isEmpty() ? 0 : Integer.parseInt(head.header("Content-Length").getFirst()));
        }
        return new Answer(head.status(), headers, new String(body, StandardCharsets.UTF_8));
    }

    private static String line(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int b = in.read(); b != '\n'; b = in.read()) {
            if (b < 0) {
                throw new IOException("the connection ended after: " + out);
            }
            if (b != '\r') {
                out.write(b);
            }
        }
        return out.toString(StandardCharsets.ISO_8859_1);
    }

    private synchronized SSLContext context() throws Exception {
        if (tls == null) {
            byte[] root = copyFileFromContainer("/data/caddy/pki/authorities/local/root.crt", InputStream::readAllBytes);
            KeyStore trusted = KeyStore.getInstance(KeyStore.getDefaultType());
            trusted.load(null);
            trusted.setCertificateEntry("root", CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(root)));
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init(trusted);
            tls = SSLContext.getInstance("TLS");
            tls.init(null, factory.getTrustManagers(), null);
        }
        return tls;
    }
}
