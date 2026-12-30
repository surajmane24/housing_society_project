package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestDatabase;
import com.hsp.common.testsupport.TestLogin;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

/**
 * B-104: "System status" while the database is away. A class of its own with a short wait for a connection from its start, because a running pool takes over another
 * wait only after a while: so the outage lasts less than 4 seconds, and the other test applications on the same database hardly notice it.
 */
@TestPropertySource(properties = "spring.datasource.hikari.connection-timeout=3000")
class StatusWithoutDatabaseIT extends AbstractIntegrationTest {

    private static final String STATUS = "/api/v1/status";

    /** The pool gives out a connection that was used in the last 500 ms without a check, so for that long it can still be a dead one. */
    private static final long UNCHECKED_MILLIS = 600;

    @Autowired TestLogin login;
    @LocalServerPort int port;

    /**
     * The screens say "Not reachable" for every error. The answer tells neither the database nor anything of it. Without the database the login check cannot read the
     * session, and that is a 401 on every address today (listed in the notes of batch 11); the apps keep the login, because the renewal is no 401 then.
     */
    @Test
    void withoutTheDatabaseItIsAnErrorWithoutADetail() throws Exception {
        String token = login.active(Set.of(Role.SOCIETY_ADMIN)).bearer();
        assertThat(ask(token).statusCode()).isEqualTo(200);
        JdbcTemplate owner = OwnerJdbc.template();
        try {
            owner.execute("alter role " + TestDatabase.APP_USER + " nologin");
            owner.queryForList("select pg_terminate_backend(pid) from pg_stat_activity where usename = ?", TestDatabase.APP_USER);
            tellsNothing(ask(token)); // the connection was cut a moment ago
            Thread.sleep(UNCHECKED_MILLIS);
            tellsNothing(ask(token)); // no connection at all
        } finally {
            owner.execute("alter role " + TestDatabase.APP_USER + " login");
        }
        Thread.sleep(UNCHECKED_MILLIS);
        assertThat(ask(token).statusCode()).as("and back again by itself").isEqualTo(200);
    }

    private static void tellsNothing(HttpResponse<String> answer) {
        assertThat(answer.statusCode()).as(answer.body()).isGreaterThanOrEqualTo(400);
        assertThat(answer.body()).doesNotContain("UP").doesNotContainIgnoringCase("jdbc").doesNotContainIgnoringCase("hikari").doesNotContainIgnoringCase("postgres").doesNotContainIgnoringCase("sql")
                .doesNotContain("Exception").doesNotContain(TestDatabase.APP_USER);
    }

    private HttpResponse<String> ask(String token) throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + STATUS)).header("Authorization", token).build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
