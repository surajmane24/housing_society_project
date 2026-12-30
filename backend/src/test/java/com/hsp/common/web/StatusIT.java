package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestDatabase;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * B-104 (AC-B104.1, .2): what "System status" asks. Every role, an invited person and nobody without a login: {@link AbstractPermissionMatrixIT}. Behind the proxy, where
 * {@code /actuator} stays closed: {@code infra/server/smoke.sh} and {@code ProxyIT}.
 */
class StatusIT extends AbstractPermissionMatrixIT {

    private static final String STATUS = "/api/v1/status";

    @Autowired MutableClock clock;
    @Autowired HikariDataSource pool;
    @LocalServerPort int port;

    @Override
    protected List<Action> actions() {
        return List.of(new Action("GET /status", Permission.PROFILE_OWN, id -> get(STATUS)));
    }

    @AfterEach
    void theClockIsRightAgain() {
        clock.reset();
    }

    @Test
    void everyRoleReadsOneWordAndNothingElse() throws Exception {
        for (Role role : Role.values()) {
            MockHttpServletResponse answer = mvc.perform(get(STATUS).header("Authorization", login.active(Set.of(role)).bearer())).andReturn().getResponse();
            assertThat(answer.getStatus()).as(role.name()).isEqualTo(200);
            assertThat(answer.getContentAsString()).as(role.name()).isEqualTo("{\"status\":\"UP\"}");
            assertThat(answer.getHeaders("Cache-Control")).as(role.name()).containsExactly("no-store");
        }
    }

    @Test
    void withoutALoginThatHoldsItSaysNothing() throws Exception {
        LoggedIn person = login.active(Set.of(Role.TENANT));
        LoggedIn gone = login.active(Set.of(Role.OWNER));
        OwnerJdbc.template().update("update login_session set ended_at = now(), end_reason = 'LOGOUT' where id = ?", gone.sessionId());
        nothing(null, "no login");
        nothing("Bearer nonsense", "no token of ours");
        nothing(gone.bearer(), "a session that has ended");
        clock.advance(Duration.ofMinutes(20));
        nothing(person.bearer(), "a token that has expired");
    }

    private void nothing(String authorization, String who) throws Exception {
        var call = get(STATUS);
        MockHttpServletResponse answer = mvc.perform(authorization == null ? call : call.header("Authorization", authorization)).andReturn().getResponse();
        assertThat(answer.getStatus()).as(who).isEqualTo(401);
        assertThat(answer.getContentAsString()).as(who).doesNotContain("UP").contains("UNAUTHORIZED");
    }

    /**
     * The screens say "Not reachable" for every error. The answer tells neither the database nor anything of it. Without the database the login check cannot read the
     * session, and that is a 401 on every address today (listed in the notes of batch 11); the apps keep the login, because the renewal is no 401 then.
     */
    @Test
    void withoutTheDatabaseItIsAnErrorWithoutADetail() throws Exception {
        String token = login.active(Set.of(Role.SOCIETY_ADMIN)).bearer();
        assertThat(ask(token).statusCode()).isEqualTo(200);
        JdbcTemplate owner = OwnerJdbc.template();
        long wait = pool.getConnectionTimeout();
        pool.setConnectionTimeout(1000);
        try {
            owner.execute("alter role " + TestDatabase.APP_USER + " nologin");
            owner.queryForList("select pg_terminate_backend(pid) from pg_stat_activity where usename = ?", TestDatabase.APP_USER);
            HttpResponse<String> answer = ask(token);
            assertThat(answer.statusCode()).as(answer.body()).isGreaterThanOrEqualTo(400);
            assertThat(answer.body()).doesNotContain("UP").doesNotContainIgnoringCase("jdbc").doesNotContainIgnoringCase("hikari").doesNotContainIgnoringCase("postgres").doesNotContainIgnoringCase("sql")
                    .doesNotContain("Exception").doesNotContain(TestDatabase.APP_USER);
        } finally {
            owner.execute("alter role " + TestDatabase.APP_USER + " login");
            pool.setConnectionTimeout(wait);
        }
        assertThat(ask(token).statusCode()).as("and back again by itself").isEqualTo(200);
    }

    private HttpResponse<String> ask(String token) throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + STATUS)).header("Authorization", token).build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
