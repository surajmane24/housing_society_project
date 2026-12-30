package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.account.service.PersonLoginEmailService;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.common.time.BusinessTime;
import com.hsp.common.time.DateText;
import com.hsp.notification.api.MailClass;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

/** F-025, written by the security tester: the messages about a changed login address and the daily limit of the account mails. */
class AccountMailLimitSecurityTesterIT extends MailpitSupport {

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;
    @Autowired NotificationTestSupport nts;
    @Autowired PersonLoginEmailService loginEmails;
    final JdbcTemplate owner = OwnerJdbc.template();

    private static final UUID ALL = new UUID(0, 0);

    /** A day of its own: the application logs "the limit is reached" once a day and server, and EmailDeliveryIT looks for that line on the real day. */
    @BeforeEach
    void anotherDay() {
        owner.update("delete from mail_daily_count");
        clock.advance(Duration.ofDays(3));
    }

    @AfterEach
    void realDay() {
        clock.reset();
        owner.update("delete from mail_daily_count");
    }

    private void useUp(MailClass mailClass, UUID scope, int limit) {
        owner.update("insert into mail_daily_count (day, mail_class, scope_id, sent) values (?, ?, ?, ?) on conflict (day, mail_class, scope_id) do update set sent = excluded.sent",
                BusinessTime.today(clock), mailClass.name(), scope, limit);
    }

    private void nextDay(UUID society) {
        LocalDate tomorrow = BusinessTime.today(clock).plusDays(1);
        clock.setToday(tomorrow);
        clock.advance(Duration.ofHours(-12).plusMinutes(6));
        nts.sendOnly(society);
        nts.sendOnly(society);
    }

    private String fresh() {
        return "after" + UUID.randomUUID().toString().substring(0, 12) + "@example.in";
    }

    private ResultActions own(LoggedIn in, String path, String body) throws Exception {
        return mvc.perform(post("/api/v1/me/login-email/change" + path).header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String codeIn(String mailbox) throws Exception {
        Matcher code = Pattern.compile("(?<![0-9])[0-9]{6}(?![0-9])").matcher(mailsTo(mailbox, 5000).getFirst().get("Text").asString());
        assertThat(code.find()).isTrue();
        return code.group();
    }

    /**
     * Was {@code knownGap_atTheDailyLimitTheOldMailboxIsNotTold}, the finding of {@code 05-security-report.md}: at the limit the change was made and the old
     * mailbox was not told (AC-9.5). Closed by B-091 and turned round: on the two ways inside a society the mailbox is told the next day, once, with the real time of
     * the change (AC-B091.1 to .3); after a change by the operator it is told at once, because his message needs no place (AC-B113.5). Also when every other class has
     * used up its day.
     */
    @ParameterizedTest
    @ValueSource(strings = {"self", "admin", "operator"})
    void atTheDailyLimitTheOldMailboxIsToldTheNextDay(String way) throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn person = login.active(admin.society(), Set.of(Role.TREASURER));
        UUID society = admin.society().getId();
        String before = TestPeople.emailOf(person.person().getMobile());
        String after = fresh();
        if (way.equals("self")) {
            own(person, "", "").andExpect(status().isOk());
            own(person, "/current-code", "{\"code\":\"" + codeIn(before) + "\"}").andExpect(status().isOk());
            own(person, "/new-address", "{\"email\":\"" + after + "\"}").andExpect(status().isOk());
        }
        int mailsBefore = mailsTo(before, 0).size();
        useUp(MailClass.CHANGED, ALL, 40);
        useUp(MailClass.ACCOUNT, ALL, 160);
        String when = DateText.dateTime(clock.instant());
        switch (way) {
            case "self" -> own(person, "/new-code", "{\"email\":\"" + after + "\",\"code\":\"" + codeIn(after) + "\"}").andExpect(status().isOk());
            case "admin" -> mvc.perform(put("/api/v1/people/" + person.member().getId() + "/login-email").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + after + "\",\"version\":0,\"confirmed\":true}")).andExpect(status().isOk());
            default -> SocietyContext.runAs(society, () -> loginEmails.changeByOperator(person.person().getMobile(), EmailAddress.of(after)));
        }
        assertThat(owner.queryForObject("select email from person where id = ?", String.class, person.person().getId())).isEqualTo(after);
        boolean operator = way.equals("operator");
        assertThat(mailsTo(before, operator ? 5000 : 700)).as(operator ? "at once" : "no place today").hasSize(mailsBefore + (operator ? 1 : 0));
        // the message to the new mailbox is left out as before; only that to the former one waits
        assertThat(owner.queryForObject("select count(*) from delivery where recipient_member_id = ? and reason = 'DAILY_EMAIL_LIMIT'", Integer.class, person.member().getId())).isEqualTo(1);
        assertThat(waiting(society)).isEqualTo(operator ? List.of() : List.of(before));
        // the person himself sees the change in the app at once
        nts.process(society);
        assertThat(nts.inboxOf(person.member().getId())).extracting(i -> i.get("type")).contains("LOGIN_EMAIL_CHANGED");

        nextDay(society);
        List<JsonNode> mails = mailsTo(before, 5000);
        assertThat(mails).hasSize(mailsBefore + 1);
        String text = mails.stream().filter(m -> m.get("Subject").asString().contains("changed")).findFirst().orElseThrow().get("Text").asString();
        assertThat(text).as("the real time, not that of the mail").contains("was changed on " + when.substring(0, 11)).doesNotContain(after)
                .contains(way.equals("self") ? "If this was not you" : way.equals("admin") ? "by your Society Admin" : "by the platform operator");
        assertThat(waiting(society)).isEmpty();
    }

    private List<String> waiting(UUID society) {
        return owner.queryForList("select to_address from held_mail where society_id = ?", String.class, society);
    }

    /** The message is about the person himself: it waits and goes out whatever became of him meanwhile, also when he was removed. */
    @Test
    void whoeverThePersonIsNowHisFormerMailboxIsTold() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        useUp(MailClass.CHANGED, admin.society().getId(), 40); // the share of the society is enough to make it wait
        Map<Member, String> people = new LinkedHashMap<>();
        for (String then : List.of("INVITED", "DEACTIVATED", "REMOVED")) {
            Member m = login.member(admin.society(), Set.of(Role.OWNER), MemberStatus.INVITED);
            people.put(m, then);
            mvc.perform(put("/api/v1/people/" + m.getId() + "/login-email").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"" + fresh() + "\",\"version\":0,\"confirmed\":true}")).andExpect(status().isOk());
            if (then.equals("DEACTIVATED")) {
                owner.update("update society_member set status = 'DEACTIVATED' where id = ?", m.getId());
            } else if (then.equals("REMOVED")) {
                owner.update("update society_member set deleted_at = now(), deleted_by = 'test' where id = ?", m.getId());
            }
        }
        assertThat(waiting(admin.society().getId())).hasSize(3);
        nextDay(admin.society().getId());
        for (Map.Entry<Member, String> p : people.entrySet()) {
            assertThat(mailsTo(TestPeople.emailOf(p.getKey().getPerson().getMobile()), 5000)).as(p.getValue()).hasSize(1);
        }
        assertThat(waiting(admin.society().getId())).isEmpty();
    }

    /** AC-B091.4: a society that used its share neither stops the messages of another one nor the codes of its people. */
    @Test
    void oneSocietyCannotStopTheMessagesOfAnother() throws Exception {
        LoggedIn busy = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn other = login.active(Set.of(Role.SOCIETY_ADMIN));
        for (MailClass c : List.of(MailClass.CHANGED, MailClass.ACCOUNT)) {
            useUp(c, busy.society().getId(), 1000);
        }
        Member person = login.member(other.society(), Set.of(Role.OWNER), MemberStatus.ACTIVE);
        String after = fresh();
        mvc.perform(put("/api/v1/people/" + person.getId() + "/login-email").header("Authorization", other.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + after + "\",\"version\":0,\"confirmed\":true}")).andExpect(status().isOk());
        assertThat(mailsTo(TestPeople.emailOf(person.getPerson().getMobile()), 5000)).hasSize(1);
        assertThat(mailsTo(after, 5000)).hasSize(1);
        own(other, "", "").andExpect(status().isOk());
        own(busy, "", "").andExpect(status().isTooManyRequests());
    }

    /** AC-B091.5: no place for a code of a change: 429 with the wait, and nothing happened: no code, no start counted, and what was open before still counts. */
    @Test
    void withoutAPlaceForItsCodeAChangeDoesNotBegin() throws Exception {
        LoggedIn person = login.active(Set.of(Role.OWNER));
        String before = TestPeople.emailOf(person.person().getMobile());
        own(person, "", "").andExpect(status().isOk());
        String code = codeIn(before);
        UUID member = person.member().getId();
        List<Map<String, Object>> rows = traces(member);

        useUp(MailClass.ACCOUNT, ALL, 160);
        long wait = Duration.between(clock.instant(), BusinessTime.startOfDay(BusinessTime.today(clock).plusDays(1))).toSeconds();
        own(person, "", "").andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.limit").value("account-mail"))
                .andExpect(jsonPath("$.retryAfterSeconds").value(org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.greaterThan((int) wait - 30),
                        org.hamcrest.Matchers.lessThanOrEqualTo((int) wait)))).andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Nothing was changed")));
        assertThat(traces(member)).as("codes, starts, messages").isEqualTo(rows);
        own(person, "/current-code", "{\"code\":\"" + code + "\"}").andExpect(status().isOk()).andExpect(jsonPath("$.step").value("ENTER_NEW"));
        rows = traces(member);
        own(person, "/new-address", "{\"email\":\"" + fresh() + "\"}").andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("account-mail"));
        assertThat(traces(member)).isEqualTo(rows);

        // one place left is enough for one code: the sender takes no second one
        useUp(MailClass.ACCOUNT, ALL, 159);
        String after = fresh();
        own(person, "/new-address", "{\"email\":\"" + after + "\"}").andExpect(status().isOk());
        assertThat(mailsTo(after, 5000)).hasSize(1);
        assertThat(owner.queryForObject("select sent from mail_daily_count where mail_class = 'ACCOUNT' and scope_id = ? and day = ?", Integer.class, ALL, BusinessTime.today(clock)))
                .isEqualTo(160);
    }

    /** What a start or a new address leaves behind. */
    private List<Map<String, Object>> traces(UUID member) {
        List<Map<String, Object>> out = new ArrayList<>();
        out.addAll(owner.queryForList("select id, purpose, used_at, proved_at from email_confirmation where member_id = ? order by created_at", member));
        out.addAll(owner.queryForList("select id, action from action_attempt where member_id = ? order by attempted_at", member));
        out.addAll(owner.queryForList("select id, status from delivery where recipient_member_id = ? order by created_at", member));
        out.addAll(owner.queryForList("select count(*) as hashes from mail_address_attempt"));
        return out;
    }
}
