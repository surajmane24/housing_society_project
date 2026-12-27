package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.common.time.BusinessTime;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** F-025, written by the security tester: the messages about a changed login address and the daily limit of the account mails. */
class AccountMailLimitSecurityTesterIT extends MailpitSupport {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;
    final JdbcTemplate owner = OwnerJdbc.template();

    /** A day of its own: the application logs "the limit is reached" once a day and server, and EmailDeliveryIT looks for that line on the real day. */
    @BeforeEach
    void anotherDay() {
        clock.advance(Duration.ofDays(3));
    }

    @AfterEach
    void realDay() {
        clock.reset();
    }

    /** Finding of {@code 05-security-report.md}: at the limit the change is made and the old mailbox is not told (AC-9.5). Turn it round when it is closed. */
    @Test
    void knownGap_atTheDailyLimitTheOldMailboxIsNotTold() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        Member person = login.member(admin.society(), Set.of(Role.TREASURER), MemberStatus.ACTIVE);
        String before = TestPeople.emailOf(person.getPerson().getMobile());
        UUID all = new UUID(0, 0);
        LocalDate day = BusinessTime.today(clock);
        try {
            owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, 'ACCOUNT', ?, 200) "
                    + "on conflict (day, mail_class, scope_id) do update set sent = 200", day, all);
            mvc.perform(put("/api/v1/people/" + person.getId() + "/login-email").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"after" + UUID.randomUUID().toString().substring(0, 12) + "@example.in\",\"version\":" + person.getVersion() + ",\"confirmed\":true}"))
                    .andExpect(status().isOk());
            assertThat(noMailTo(before)).isTrue();
            assertThat(owner.queryForObject("select count(*) from delivery where recipient_member_id = ? and reason = 'DAILY_EMAIL_LIMIT'", Integer.class, person.getId()))
                    .isEqualTo(2);
        } finally {
            owner.update("delete from mail_daily_count where day = ?", day);
        }
    }
}
