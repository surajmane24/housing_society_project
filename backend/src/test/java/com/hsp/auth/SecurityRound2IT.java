package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.people.entity.MemberStatus;
import com.jayway.jsonpath.JsonPath;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Security Tester, F-002 slice A fix round, round 2. Tests named {@code knownGap_} record an open finding of
 * {@code 05-security-report.md}; when the finding is fixed they fail and must be turned round.
 */
class SecurityRound2IT extends AbstractIntegrationTest {

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void reset() {
        clock.reset();
    }

    private static String refreshToken(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.refreshToken");
    }

    /**
     * SEC-23: the owner of one session (any resident) writes one audit row for nearly every request, without a limit:
     * use a token 10 times (9 rows), take one of the new tokens, repeat. The audit log is append-only and never cleaned.
     * Turn round when the rows of {@code SESSION_RENEWED_AGAIN} per session are capped.
     */
    @Test
    void knownGap_oneSessionWritesAnAuditRowForNearlyEveryRenewal() throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        login.member(login.society(), m, "Neha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String token = refreshToken(api.login(m, sender.lastCode(m).orElseThrow(), "MOBILE").andReturn());
        int requests = 0;
        for (int round = 0; round < 10; round++) {
            String next = null;
            for (int use = 1; use <= 10; use++) {
                next = refreshToken(api.refreshWithBody(token).andExpect(status().isOk()).andReturn());
                requests++;
            }
            token = next;
        }
        Integer rows = jdbc.queryForObject("select count(*) from audit_log where action = 'SESSION_RENEWED_AGAIN' and actor = "
                + "(select id::text from person where mobile = ?)", Integer.class, m.e164());
        assertThat(requests).isEqualTo(100);
        assertThat(rows).as("one session, 100 renewals").isEqualTo(90);
    }

    /** SEC-12 (round 2): wrong codes with invented request ids never touch the tries of the person's own code. */
    @Test
    void inventedRequestIdsUseNoTryAndRecordNothing() throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        login.member(login.society(), m, "Neha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String id = api.lastRequestId(m);
        String code = sender.lastCode(m).orElseThrow();
        String attacker = TestLogin.randomAddress();
        int before = jdbc.queryForObject("select count(*) from login_failure", Integer.class);
        for (int i = 0; i < 30; i++) {
            api.loginWithId(java.util.UUID.randomUUID().toString(), m, i % 2 == 0 ? code : "123456", "WEB", attacker)
                    .andExpect(status().isBadRequest());
        }
        assertThat(jdbc.queryForObject("select attempts from login_code where id = ?::uuid", Integer.class, id)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from login_failure", Integer.class)).isEqualTo(before);
        api.loginWithId(id, m, code, "WEB", TestLogin.randomAddress()).andExpect(status().isOk());
    }
}
