package com.hsp.common.rls;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.auth.dto.ClientType;
import com.hsp.auth.service.SessionService;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.store.AccessDirectory;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/** B-032 (F-024/INFO-4): the seal covers expires_at and last_used_at, an ended session has none, and it is checked on every request. */
class SessionSealCoverageIT extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired SessionService sessionService;
    @Autowired TransactionTemplate tx;
    @Autowired RlsFixture fixture;
    final JdbcTemplate owner = OwnerJdbc.template();

    private SessionService.IssuedSession session(String society) throws Exception {
        RlsFixture.Data a = fixture.society(society);
        return tx.execute(s -> sessionService.create(new AccessDirectory.Access(a.admin().person().getId(), a.admin().member().getId(),
                a.societyId(), Set.of(), MemberStatus.ACTIVE), ClientType.MOBILE));
    }

    private ResultActions me(SessionService.IssuedSession s) throws Exception {
        return mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + s.accessToken()));
    }

    private ResultActions refresh(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + token + "\"}"));
    }

    private String endReason(SessionService.IssuedSession s) {
        return owner.queryForObject("select end_reason from login_session where id = ?", String.class, s.sessionId());
    }

    @Test
    void aLongerExpiryWrittenBySqlIsRefusedAndEndedAsTampered() throws Exception {
        var s = session("TA");
        me(s).andExpect(status().isOk());
        owner.update("update login_session set expires_at = expires_at + interval '1 day' where id = ?", s.sessionId());
        me(s).andExpect(status().isUnauthorized());
        refresh(s.refreshToken()).andExpect(status().isUnauthorized());
        assertThat(endReason(s)).isEqualTo("TAMPERED");
    }

    @Test
    void anEarlierLastUseWrittenBySqlIsRefusedAndEndedAsTampered() throws Exception {
        var s = session("TB");
        owner.update("update login_session set last_used_at = last_used_at - interval '1 minute' where id = ?", s.sessionId());
        me(s).andExpect(status().isUnauthorized());
        refresh(s.refreshToken()).andExpect(status().isUnauthorized());
        assertThat(endReason(s)).isEqualTo("TAMPERED");
    }

    @Test
    void anEndedSessionHasNoSealAndCannotBeUnended() throws Exception {
        var s = session("TC");
        sessionService.endSession(s.sessionId(), "LOGOUT");
        assertThat(owner.queryForObject("select seal is null from login_session where id = ?", Boolean.class, s.sessionId())).isTrue();
        owner.update("update login_session set ended_at = null, end_reason = null where id = ?", s.sessionId());
        me(s).andExpect(status().isUnauthorized());
        refresh(s.refreshToken()).andExpect(status().isUnauthorized());
    }

    @Test
    void aSessionWithoutASealIsRefusedAsAfterV14() throws Exception {
        var s = session("TD");
        owner.update("update login_session set seal = null where id = ?", s.sessionId());
        me(s).andExpect(status().isUnauthorized());
        refresh(s.refreshToken()).andExpect(status().isUnauthorized());
    }

    @Test
    void anUntouchedSessionWorksAndRenewsTwice() throws Exception {
        var s = session("TE");
        me(s).andExpect(status().isOk());
        String token = s.refreshToken();
        for (int i = 0; i < 2; i++) {
            String body = refresh(token).andExpect(status().isOk()).andExpect(jsonPath("$.personId").exists()).andReturn().getResponse().getContentAsString();
            token = com.jayway.jsonpath.JsonPath.read(body, "$.refreshToken");
            String access = com.jayway.jsonpath.JsonPath.read(body, "$.accessToken");
            mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + access)).andExpect(status().isOk());
        }
    }
}
