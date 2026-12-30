package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

/** AC-9.7 on the real server (Tomcat, security, Jackson): the limit works with a length, and without one (chunked). */
class RequestBodyLimitIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @LocalServerPort int port;

    private HttpResponse<String> send(String bearer, String body, boolean chunked) throws Exception {
        return send("/api/v1/_test/limited", bearer, body, chunked);
    }

    private HttpResponse<String> send(String path, String bearer, String body, boolean chunked) throws Exception {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).header("Content-Type", "application/json")
                .POST(chunked ? HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(bytes)) : HttpRequest.BodyPublishers.ofByteArray(bytes));
        if (bearer != null) {
            b.header("Authorization", bearer);
        }
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    private static String body(int nameLength) {
        return "{\"name\":\"" + "x".repeat(nameLength) + "\"}";
    }

    @Test
    void aBodyUnderTheLimitIsRead() throws Exception {
        String bearer = login.active(Set.of(Role.SOCIETY_ADMIN)).bearer();
        assertThat(send(bearer, body(500), false).statusCode()).isEqualTo(200);
        assertThat(send(bearer, body(500), true).statusCode()).isEqualTo(200);
    }

    @Test
    void aBodyOverTheLimitIs413WithAndWithoutALength() throws Exception {
        String bearer = login.active(Set.of(Role.SOCIETY_ADMIN)).bearer();
        for (boolean chunked : new boolean[] {false, true}) {
            HttpResponse<String> r = send(bearer, body(20_000), chunked);
            assertThat(r.statusCode()).as("chunked " + chunked).isEqualTo(413);
            assertThat(r.body()).contains("REQUEST_TOO_LARGE").contains("requestId");
        }
    }

    /** AC-9.7 "before any other check": with a length the size is looked at before the login, on a path that needs one. */
    @Test
    void theSizeComesBeforeTheLoginCheck() throws Exception {
        assertThat(send("/api/v1/_probe/limited", null, body(500), false).statusCode()).isEqualTo(401);
        assertThat(send("/api/v1/_probe/limited", null, body(20_000), false).statusCode()).isEqualTo(413);
    }
}
