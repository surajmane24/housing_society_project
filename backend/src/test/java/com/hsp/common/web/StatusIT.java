package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractPermissionMatrixIT;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * B-104 (AC-B104.1, .2): what "System status" asks. Every role, an invited person and nobody without a login: {@link AbstractPermissionMatrixIT}. Behind the proxy, where
 * {@code /actuator} stays closed: {@code infra/server/smoke.sh} and {@code ProxyIT}.
 */
class StatusIT extends AbstractPermissionMatrixIT {

    private static final String STATUS = "/api/v1/status";

    @Autowired MutableClock clock;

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
}
