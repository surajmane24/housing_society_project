package com.hsp.server;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.TestProxy;
import com.hsp.common.testsupport.TestProxy.Answer;
import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * AC-B004.13, .15, .18: the real {@code infra/server/Caddyfile} in front of a small server that notes every request that reaches it. That the real API gets the address of
 * the caller is {@link ProxyLimitsIT}; the default figures are {@link ProxyDefinitionTest}. Only the waiting time is shorter here: 6 seconds.
 */
class ProxyIT {

    private record Reached(String path, Map<String, List<String>> headers, int bytes) {}

    private static final List<Reached> REACHED = new CopyOnWriteArrayList<>();
    private static HttpServer upstream;
    private static TestProxy proxy;

    @BeforeAll
    static void start() throws Exception {
        upstream = HttpServer.create(new InetSocketAddress(0), 0);
        upstream.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "upstream");
            t.setDaemon(true);
            return t;
        }));
        upstream.createContext("/", exchange -> {
            try (exchange) {
                byte[] body = exchange.getRequestBody().readAllBytes();
                REACHED.add(new Reached(exchange.getRequestURI().toString(), exchange.getRequestHeaders(), body.length));
                String wait = exchange.getRequestURI().getQuery();
                if (wait != null && wait.startsWith("wait=")) {
                    Thread.sleep(1000L * Integer.parseInt(wait.substring(5)));
                }
                // as Spring Security does on a secure request
                exchange.getResponseHeaders().set("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains");
                byte[] answer = "from the server behind".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, answer.length);
                exchange.getResponseBody().write(answer);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        upstream.start();
        proxy = new TestProxy(upstream.getAddress().getPort()).withEnv("HSP_PROXY_TIMEOUT", "6s");
        proxy.start();
    }

    @AfterAll
    static void stop() {
        proxy.stop();
        upstream.stop(0);
    }

    @BeforeEach
    void nothingYet() {
        REACHED.clear();
    }

    private static Answer api(String head, byte[] body) throws Exception {
        return proxy.tls(TestProxy.API_HOST, head, body);
    }

    private static byte[] bytes(int n) {
        byte[] b = new byte[n];
        java.util.Arrays.fill(b, (byte) ' ');
        return b;
    }

    // ---- AC-B004.13 ----

    @Test
    void everyAnswerTellsTheBrowserToUseHttpsOnly() throws Exception {
        for (String host : List.of(TestProxy.API_HOST, TestProxy.WEB_HOST)) {
            Answer a = proxy.tls(host, "GET /somewhere", new byte[0]);
            assertThat(a.status()).as(host).isEqualTo(200);
            assertThat(a.body()).isEqualTo("from the server behind");
            assertThat(a.header("Strict-Transport-Security")).containsExactly("max-age=31536000");
        }
        assertThat(api("POST /x\nContent-Type: application/json\nContent-Length: 70000", new byte[0]).header("Strict-Transport-Security")).containsExactly("max-age=31536000");
    }

    @Test
    void plainHttpCarriesNoData() throws Exception {
        for (String host : List.of(TestProxy.API_HOST, TestProxy.WEB_HOST)) {
            Answer page = proxy.plain(host, "GET /login?x=1", new byte[0]);
            assertThat(page.status()).isEqualTo(308);
            assertThat(page.header("Location")).containsExactly("https://" + host + "/login?x=1");
            assertThat(page.body()).isEmpty();
            Answer data = proxy.plain(host, "POST /api/v1/auth/otp\nContent-Type: application/json\nContent-Length: 2", "{}".getBytes(StandardCharsets.UTF_8));
            assertThat(data.status()).isEqualTo(403);
            assertThat(data.body()).isEmpty();
        }
        assertThat(REACHED).isEmpty();
    }

    // ---- AC-B004.18 ----

    @ParameterizedTest
    @CsvSource({"/api/v1/auth/otp,application/json,65536,REQUEST_TOO_LARGE", "/api/v1/auth/otp,text/plain,65536,REQUEST_TOO_LARGE",
            "/api/v1/opening-balances,application/json,1048576,REQUEST_TOO_LARGE", "/api/v1/one-time-charges/preview,application/json,1048576,REQUEST_TOO_LARGE",
            "/api/v1/charge-heads/6f1c/flats,application/json,1048576,REQUEST_TOO_LARGE", "/api/v1/charge-heads/6f1c/flats/more,application/json,65536,REQUEST_TOO_LARGE",
            "/api/v1/expenses,multipart/form-data; boundary=x,5505024,FILE_TOO_LARGE"})
    void aBodyThatIsTooLargeNeverReachesTheApi(String path, String type, int limit, String code) throws Exception {
        String head = "POST " + path + "\nContent-Type: " + type + "\nContent-Length: ";
        Answer refused = api(head + (limit + 1), new byte[0]); // refused by its length: the body is not even waited for
        assertThat(refused.status()).isEqualTo(413);
        assertThat((String) JsonPath.read(refused.body(), "$.code")).isEqualTo(code);
        assertThat(refused.header("Content-Type")).containsExactly("application/problem+json");
        assertThat(refused.header("Access-Control-Allow-Origin")).as("the web app can read it").containsExactly(TestProxy.WEB_ORIGIN);
        assertThat(REACHED).isEmpty();

        assertThat(api(head + limit, bytes(limit)).status()).isEqualTo(200);
        assertThat(REACHED).singleElement().satisfies(r -> assertThat(r.bytes()).isEqualTo(limit));
    }

    /** A body without its length: refused when it says what it is, and cut at the limit when it does not even say that. */
    @Test
    void aBodyThatHidesItsLengthIsRefused() throws Exception {
        String chunk = Integer.toHexString(70_000) + "\r\n" + " ".repeat(70_000) + "\r\n0\r\n\r\n";
        for (String type : List.of("application/json", "multipart/form-data; boundary=x")) {
            assertThat(api("POST /api/v1/auth/otp\nContent-Type: " + type + "\nTransfer-Encoding: chunked", chunk.getBytes(StandardCharsets.US_ASCII)).status()).as(type).isEqualTo(411);
        }
        assertThat(api("POST /api/v1/auth/otp\nTransfer-Encoding: chunked", chunk.getBytes(StandardCharsets.US_ASCII)).status()).isEqualTo(413);
        assertThat(REACHED).isEmpty();
    }

    // ---- AC-B004.15 ----

    @Test
    void aSlowAnswerPassesUntilTheTimeLimitOnly() throws Exception {
        assertThat(api("GET /export?wait=4", new byte[0]).body()).isEqualTo("from the server behind");
        Answer cut = api("GET /export?wait=8", new byte[0]);
        assertThat(cut.status()).isEqualTo(504);
        assertThat(cut.header("Access-Control-Allow-Origin")).containsExactly(TestProxy.WEB_ORIGIN);
    }

    // ---- the rest of the definition ----

    @ParameterizedTest
    @ValueSource(strings = {"/actuator", "/actuator/health", "/%61ctuator/health", "/ACTUATOR/health", "//actuator/health", "/api/../actuator/health"})
    void theAddressesForTheOperatorAreNotForwarded(String path) throws Exception {
        assertThat(api("GET " + path, new byte[0]).status()).isEqualTo(404);
        assertThat(REACHED).isEmpty();
    }

    /** AC-B004.14, first half: whatever the caller says about his address, HSP gets the one that the proxy sees, once. */
    @ParameterizedTest
    @ValueSource(strings = {"X-Forwarded-For: 203.0.113.7", "X-Forwarded-For: 203.0.113.7, 203.0.113.8", "x-forwarded-for: 203.0.113.7\nX-Forwarded-For: 203.0.113.8",
            "X-Forwarded-For: 203.0.113.7\nConnection: close, X-Forwarded-For", "X-Real-IP: 203.0.113.7", "Forwarded: for=203.0.113.7;proto=http"})
    void anInventedAddressIsThrownAway(String invented) throws Exception {
        assertThat(api("GET /me\nX-Forwarded-Proto: http\nX-Forwarded-Port: 1\n" + invented, new byte[0]).status()).isEqualTo(200);
        Map<String, List<String>> got = REACHED.getFirst().headers();
        assertThat(got.get("X-forwarded-for")).containsExactly(proxy.gateway());
        assertThat(got.get("X-forwarded-proto")).containsExactly("https");
        assertThat(got.toString()).doesNotContain("203.0.113.");
        assertThat(got).doesNotContainKeys("Forwarded", "X-real-ip", "X-forwarded-port");
    }
}
