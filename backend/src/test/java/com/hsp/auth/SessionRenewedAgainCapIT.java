package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.limit.LimitRows;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.society.entity.Society;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** AC-B004.7 (SEC-25): one person writes at most 60 rows {@code SESSION_RENEWED_AGAIN} an hour over all his sessions; the sessions do not notice. */
class SessionRenewedAgainCapIT extends AbstractIntegrationTest {

    @Autowired AuthApi api;
    @Autowired TestLogin login;
    @Autowired RecordingLoginCodeSender sender;
    @Autowired MutableClock clock;
    final JdbcTemplate owner = OwnerJdbc.template();
    private LoggedIn person;

    @BeforeEach
    void person() {
        Society society = login.society();
        Member m = login.member(society, TestLogin.randomMobile(), "Neha Test", Set.of(Role.OWNER), MemberStatus.ACTIVE);
        person = new LoggedIn(society, m.getPerson(), m, null, null);
    }

    @AfterEach
    void reset() {
        clock.reset();
    }

    private String session() throws Exception {
        var mobile = person.person().getMobile();
        api.requestCode(mobile, TestLogin.randomAddress()).andExpect(status().isAccepted());
        String token = JsonPath.read(api.login(mobile, sender.lastCode(mobile).orElseThrow(), "MOBILE").andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.refreshToken");
        clock.advance(Duration.ofSeconds(61)); // the next code
        return token;
    }

    /** Renews with the token twice: the second time is "again". Gives the next token. */
    private String renewTwice(String token) throws Exception {
        String next = JsonPath.read(api.refreshWithBody(token).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.refreshToken");
        api.refreshWithBody(token).andExpect(status().isOk());
        return next;
    }

    private List<String> rows() {
        return owner.queryForList("select coalesce(detail ->> 'capped', 'no') from audit_log where action = 'SESSION_RENEWED_AGAIN' and target_id = ? order by occurred_at", String.class,
                person.member().getId());
    }

    @Test
    void theSixtyFirstRowIsNotWrittenOverTwoSessions() throws Exception {
        String one = session();
        String two = session();
        LimitRows.add(person, "RENEWED_AGAIN", 57, clock.instant(), Duration.ofMinutes(30)); // the rows of his other sessions
        one = renewTwice(one);
        two = renewTwice(two);
        one = renewTwice(one);
        assertThat(rows()).as("number 58, 59 and 60; the last one says so").containsExactly("no", "no", "true");
        for (int i = 0; i < 3; i++) {
            one = renewTwice(one);
            two = renewTwice(two);
        }
        assertThat(rows()).hasSize(3);
        assertThat(LimitRows.counted(person, "RENEWED_AGAIN")).isEqualTo(60);

        // the end of a session by a copied token is always recorded
        String copied = one;
        api.refreshWithBody(copied).andExpect(status().isOk());
        clock.advance(Duration.ofSeconds(31));
        api.refreshWithBody(copied).andExpect(status().isUnauthorized());
        assertThat(owner.queryForObject("select count(*) from audit_log where action = 'SESSION_REUSED' and target_id = ?", Integer.class, person.member().getId())).isEqualTo(1);

        // when the hour is over the other session records again
        clock.advance(Duration.ofMinutes(31));
        renewTwice(two);
        assertThat(rows()).hasSize(4);
    }

    /** The limit of one session (20 an hour, SEC-23) stays, so four sessions together would be 80. */
    @Test
    void fourSessionsWriteSixty() throws Exception {
        for (int s = 0; s < 4; s++) {
            String token = session();
            for (int i = 0; i < 22; i++) {
                token = renewTwice(token);
            }
        }
        assertThat(rows()).hasSize(60);
    }
}
