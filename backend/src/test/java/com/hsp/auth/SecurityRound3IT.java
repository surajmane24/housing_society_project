package com.hsp.auth;

import com.hsp.common.testsupport.OwnerJdbc;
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
import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Security Tester, F-002 round 3 (SEC-23). The cap of 20 {@code SESSION_RENEWED_AGAIN} rows per session and hour must
 * not hide a theft: when the cap is used up, a copied token used after the reuse window still ends the session and
 * writes {@code SESSION_REUSED}, which has no cap.
 */
class SecurityRound3IT extends AbstractIntegrationTest {

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    JdbcTemplate jdbc = OwnerJdbc.template();

    @AfterEach
    void reset() {
        clock.reset();
    }

    private static String refreshToken(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.refreshToken");
    }

    private int rows(MobileNumber m, String action) {
        return jdbc.queryForObject("select count(*) from audit_log where action = ? and actor = (select id::text from person where mobile = ?)",
                Integer.class, action, m.e164());
    }

    @Test
    void aLateReuseStillEndsTheSessionAndIsRecordedWhenTheCapIsUsedUp() throws Exception {
        MobileNumber m = TestLogin.randomMobile();
        login.member(login.society(), m, "Neha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        api.requestCode(m, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String token = refreshToken(api.login(m, sender.lastCode(m).orElseThrow(), "MOBILE").andReturn());
        // use the 20 rows of this hour up (each token: first use plus one reuse)
        for (int i = 0; i < 25; i++) {
            String next = refreshToken(api.refreshWithBody(token).andExpect(status().isOk()).andReturn());
            api.refreshWithBody(token).andExpect(status().isOk());
            token = next;
        }
        assertThat(rows(m, "SESSION_RENEWED_AGAIN")).isEqualTo(20);

        String copied = token;
        String owner = refreshToken(api.refreshWithBody(copied).andExpect(status().isOk()).andReturn());
        // a thief inside the window: works, and is not recorded because the cap of this hour is used up (the 20 rows and
        // the "capped" row of the same hour are the trace)
        api.refreshWithBody(copied).andExpect(status().isOk());
        assertThat(rows(m, "SESSION_RENEWED_AGAIN")).isEqualTo(20);

        // after the window the copy ends the session for everyone, and that is always recorded
        clock.advance(Duration.ofSeconds(31));
        api.refreshWithBody(copied).andExpect(status().isUnauthorized());
        assertThat(rows(m, "SESSION_REUSED")).isEqualTo(1);
        api.refreshWithBody(owner).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select end_reason from login_session where person_id = (select id from person where mobile = ?)",
                String.class, m.e164())).isEqualTo("REUSED");
    }
}
