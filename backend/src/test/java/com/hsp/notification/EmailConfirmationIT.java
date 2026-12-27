package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * US-6 (AC-6.1 to AC-6.7), N8 and N9, design 5.11. The "e-mail" is the recording sender of the test profile: it keeps what the real sender
 * would be given, so the test reads the code from it as a person reads it from the mail. Every table and the log are searched for the code.
 */
@ExtendWith(OutputCaptureExtension.class)
class EmailConfirmationIT extends AbstractIntegrationTest {

    private static final Pattern CODE = Pattern.compile("\\b([0-9]{6})\\b");

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    @Autowired MutableClock clock;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        email.reset();
        clock.reset();
    }

    private LoggedIn personWithEmail(String address) {
        LoggedIn in = login.active(Set.of(Role.OWNER));
        owner.update("update person set email = ?, email_confirmed_at = null where id = ?", address, in.person().getId());
        return in;
    }

    private static String address() {
        return "asha." + UUID.randomUUID().toString().substring(0, 8) + "@Example.com";
    }

    private ResultActions send(LoggedIn in) throws Exception {
        return mvc.perform(post("/api/v1/me/email-confirmation").header("Authorization", in.bearer()));
    }

    private ResultActions verify(LoggedIn in, String code) throws Exception {
        return mvc.perform(post("/api/v1/me/email-confirmation/verify").header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\"}"));
    }

    /** The code as the person reads it in the e-mail (the last one sent). */
    private String lastCode() {
        String body = email.calls().get(email.calls().size() - 1).body();
        Matcher m = CODE.matcher(body);
        assertThat(m.find()).as("six digits in the e-mail").isTrue();
        return m.group(1);
    }

    private static String wrongOf(String code) {
        return code.equals("000000") ? "000001" : "000000";
    }

    /** The clock was moved: tokens are made by this clock, so the person logs in again (MutableClock). */
    private LoggedIn again(LoggedIn in) {
        LoggedIn l = login.login(in.member(), "WEB");
        return new LoggedIn(in.society(), in.person(), in.member(), l.sessionId(), l.bearer());
    }

    private ResultActions me(LoggedIn in) throws Exception {
        return mvc.perform(get("/api/v1/me").header("Authorization", in.bearer()));
    }

    private ResultActions changeAddress(LoggedIn in, String address) throws Exception {
        long version = owner.queryForObject("select version from society_member where id = ?", Long.class, in.member().getId());
        return mvc.perform(put("/api/v1/me").header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Asha Patil\",\"email\":\"" + address + "\",\"language\":\"en\",\"version\":" + version + "}"));
    }

    /** AC-6.1: a profile with an address that was never confirmed says so (and a profile without an address is not "confirmed"). */
    @Test
    void notConfirmedByDefault() throws Exception {
        LoggedIn in = personWithEmail(address());
        me(in).andExpect(status().isOk()).andExpect(jsonPath("$.emailConfirmed").value(false));
        LoggedIn none = login.active(Set.of(Role.OWNER));
        TestPeople.withoutAddress(owner, none.person().getId());
        me(none).andExpect(jsonPath("$.emailConfirmed").value(false)).andExpect(jsonPath("$.email").doesNotExist());
    }

    /** AC-6.2: a 6-digit code goes to the address as an e-mail only (no inbox item, no push), valid 15 minutes. */
    @Test
    void sixDigitCodeEmailOnlyNoInbox() throws Exception {
        LoggedIn in = personWithEmail(address());
        Instant before = Instant.now();
        send(in).andExpect(status().isAccepted()).andExpect(jsonPath("$.validUntil").exists());
        assertThat(email.calls()).hasSize(1);
        assertThat(email.calls().get(0).type()).isEqualTo("EMAIL_CONFIRMATION_CODE");
        assertThat(email.calls().get(0).memberId()).isEqualTo(in.member().getId());
        assertThat(email.calls().get(0).body()).matches("(?s)[0-9]{6} is your HSP code to confirm this e-mail address\\. Valid for 15 minutes\\.");
        assertThat(nts.inboxOf(in.member().getId())).isEmpty();
        assertThat(nts.deliveriesOf(in.member().getId())).singleElement().satisfies(d -> assertThat(d).containsEntry("channel", "EMAIL").containsEntry("status", "SENT"));
        Instant validUntil = owner.queryForObject("select valid_until from email_confirmation where member_id = ?", java.sql.Timestamp.class, in.member().getId()).toInstant();
        assertThat(validUntil).isBetween(before.plus(Duration.ofMinutes(14)), Instant.now().plus(Duration.ofMinutes(16)));
        // it cannot be switched off: a Preference "off" for the Category does not stop it (mandatory Account Category)
        owner.update("insert into notification_preference (id, society_id, created_at, created_by, updated_at, updated_by, member_id, category, channel, enabled) "
                + "values (?, ?, now(), 'test', now(), 'test', ?, 'ACCOUNT', 'EMAIL', false)", UUID.randomUUID(), in.society().getId(), in.member().getId());
        clock.advance(Duration.ofSeconds(1));
        send(in).andExpect(status().isAccepted());
        assertThat(email.calls()).hasSize(2);
    }

    /** AC-6.3: the right code in time confirms; a wrong code says so and counts; after 5 wrong codes the code is dead. */
    @Test
    void rightWrongAndFiveWrong() throws Exception {
        LoggedIn in = personWithEmail(address());
        send(in).andExpect(status().isAccepted());
        String code = lastCode();
        for (int i = 1; i <= 5; i++) {
            verify(in, wrongOf(code)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_CODE_WRONG"))
                    .andExpect(jsonPath("$.triesLeft").value(5 - i));
        }
        verify(in, code).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_CODE_NOT_VALID"));
        me(in).andExpect(jsonPath("$.emailConfirmed").value(false));
        // a new code works again
        clock.advance(Duration.ofSeconds(1));
        send(in).andExpect(status().isAccepted());
        String second = lastCode();
        verify(in, wrongOf(second)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.triesLeft").value(4));
        verify(in, second).andExpect(status().isOk()).andExpect(jsonPath("$.emailConfirmed").value(true));
        me(in).andExpect(jsonPath("$.emailConfirmed").value(true));
        assertThat(owner.queryForObject("select email_confirmed_at is not null from person where id = ?", Boolean.class, in.person().getId())).isTrue();
        // the same code cannot be used twice, and a confirmed address needs no new code
        verify(in, second).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_CODE_NOT_VALID"));
        send(in).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_ALREADY_CONFIRMED"));
        assertThat(owner.queryForObject("select count(*) from audit_log where action = 'EMAIL_CONFIRMED' and target_id = ?", Integer.class, in.member().getId())).isEqualTo(1);
    }

    /** The code is only good for 15 minutes; asking again replaces the earlier code; nobody else can use my code. */
    @Test
    void expiredReplacedAndSomeoneElsesCodeAreNotValid() throws Exception {
        LoggedIn in = personWithEmail(address());
        send(in).andExpect(status().isAccepted());
        String first = lastCode();
        clock.advance(Duration.ofSeconds(2));
        send(in).andExpect(status().isAccepted());
        String second = lastCode();
        if (!first.equals(second)) {
            verify(in, first).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_CODE_WRONG"));
        }
        LoggedIn other = personWithEmail(address());
        verify(other, second).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_CODE_NOT_VALID"));
        clock.advance(Duration.ofMinutes(16));
        in = again(in);
        verify(in, second).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_CODE_NOT_VALID"));
        me(in).andExpect(jsonPath("$.emailConfirmed").value(false));
    }

    /** AC-6.4: three codes an hour; the fourth is 429 with the time when it may be asked again. */
    @Test
    void fourthCodeInAnHourIs429WithRetryAt() throws Exception {
        LoggedIn in = personWithEmail(address());
        for (int i = 0; i < 3; i++) {
            send(in).andExpect(status().isAccepted());
            clock.advance(Duration.ofMinutes(1));
        }
        send(in).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.retryAt").exists())
                .andExpect(jsonPath("$.retryAfterSeconds").isNumber()).andExpect(header().exists("Retry-After"));
        assertThat(email.calls()).hasSize(3);
        clock.advance(Duration.ofMinutes(58));
        in = again(in);
        send(in).andExpect(status().isAccepted());
        assertThat(email.calls()).hasSize(4);
        // another person is not limited by mine
        send(personWithEmail(address())).andExpect(status().isAccepted());
    }

    /** AC-6.5: a changed address (own profile) is not confirmed again; same address in other letters stays; the open code is worthless. */
    @Test
    void changedAddressIsNotConfirmedAgain() throws Exception {
        String old = "asha." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        LoggedIn in = personWithEmail(old);
        send(in).andExpect(status().isAccepted());
        String code = lastCode();
        verify(in, code).andExpect(status().isOk());
        me(in).andExpect(jsonPath("$.emailConfirmed").value(true));
        // the same address, only in other letters: still confirmed (spaces around it: PersonEmailTest)
        changeAddress(in, old.toUpperCase()).andExpect(status().isOk()).andExpect(jsonPath("$.emailConfirmed").value(true));
        // another address: not confirmed
        String changed = "new." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        changeAddress(in, changed).andExpect(status().isOk()).andExpect(jsonPath("$.emailConfirmed").value(false));
        assertThat(owner.queryForObject("select email_confirmed_at is null from person where id = ?", Boolean.class, in.person().getId())).isTrue();
        // nothing but the code goes there: a normal message is skipped (no confirmed address)
        SocietyContext.runAs(in.society().getId(), () -> tx.execute(s -> notifications.request(NotificationRequest.of(F010Types.TEST)
                .key("c:" + UUID.randomUUID()).recipients(RecipientRule.persons(in.member().getId())).build())));
        nts.process(in.society().getId());
        assertThat(nts.deliveriesOf(in.member().getId())).filteredOn(d -> d.get("body").toString().contains("test message") && d.get("channel").equals("EMAIL")).singleElement()
                .satisfies(d -> assertThat(d).containsEntry("status", "SKIPPED").containsEntry("reason", "NO_CONFIRMED_EMAIL"));
        // the code goes to the new address and works for it
        clock.advance(Duration.ofSeconds(1));
        send(in).andExpect(status().isAccepted());
        verify(in, lastCode()).andExpect(status().isOk());
        // a code asked for the old address does not confirm the new one
        LoggedIn other = personWithEmail(address());
        send(other).andExpect(status().isAccepted());
        String stale = lastCode();
        changeAddress(other, "other." + UUID.randomUUID().toString().substring(0, 8) + "@example.com").andExpect(status().isOk());
        verify(other, stale).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_CODE_NOT_VALID"));
        me(other).andExpect(jsonPath("$.emailConfirmed").value(false));
        // F-025 BR-10: an address cannot be removed any more; a person without one (from before V31) is not confirmed and cannot ask for a code
        changeAddress(other, "").andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        TestPeople.withoutAddress(owner, other.person().getId());
        me(other).andExpect(jsonPath("$.emailConfirmed").value(false));
        send(other).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_MISSING"));
    }

    /** AC-6.6: the code is never stored readable, logged or audited; the address is never in the audit row or the log. */
    @Test
    void codeNeverStoredLoggedOrAudited(CapturedOutput output) throws Exception {
        String address = address();
        LoggedIn in = personWithEmail(address);
        send(in).andExpect(status().isAccepted());
        String code = lastCode();
        verify(in, wrongOf(code)).andExpect(status().isBadRequest());
        verify(in, code).andExpect(status().isOk());

        List<String> tables = List.of("email_confirmation", "notification_request", "notification", "inbox_item", "delivery", "delivery_attempt", "audit_log");
        for (String table : tables) {
            String all = String.join("\n", owner.queryForList("select row_to_json(t)::text from " + table + " t", String.class));
            if (table.equals("audit_log")) {
                all = String.join("\n", owner.queryForList("select row_to_json(t)::text from audit_log t where target_id = ?", String.class, in.member().getId()));
            } else if (table.equals("email_confirmation")) {
                all = String.join("\n", owner.queryForList("select row_to_json(t)::text from email_confirmation t where member_id = ?", String.class, in.member().getId()));
            } else {
                all = String.join("\n", owner.queryForList("select row_to_json(t)::text from " + table + " t where society_id = ?", String.class, in.society().getId()));
            }
            assertThat(all).as("table %s holds no code", table).doesNotContain(code);
            assertThat(all).as("table %s holds no address", table).doesNotContainIgnoringCase(address.toLowerCase());
        }
        Map<String, Object> row = owner.queryForMap("select address_hash, code_hash from email_confirmation where member_id = ?", in.member().getId());
        assertThat(row.get("code_hash").toString()).matches("[0-9a-f]{64}").doesNotContain(code);
        assertThat(row.get("address_hash").toString()).matches("[0-9a-f]{64}");
        assertThat(owner.queryForObject("select body from delivery where recipient_member_id = ?", String.class, in.member().getId()))
                .isEqualTo("\u2022\u2022\u2022\u2022\u2022\u2022 is your HSP code to confirm this e-mail address. Valid for 15 minutes.");
        assertThat(owner.queryForObject("select placeholder_values::text from notification_request where society_id = ? and type = 'EMAIL_CONFIRMATION_CODE'",
                String.class, in.society().getId())).isEqualTo("{}");
        assertThat(output.getAll()).doesNotContain(code).doesNotContainIgnoringCase(address.toLowerCase());
    }

    /** AC-6.7: nothing is unique on the address, so two persons (a couple) both confirm it. */
    @Test
    void twoPersonsSameAddress() throws Exception {
        String shared = address();
        LoggedIn first = personWithEmail(shared);
        LoggedIn second = personWithEmail(shared);
        send(first).andExpect(status().isAccepted());
        String c1 = lastCode();
        send(second).andExpect(status().isAccepted());
        String c2 = lastCode();
        verify(first, c1).andExpect(status().isOk());
        verify(second, c2).andExpect(status().isOk());
        me(first).andExpect(jsonPath("$.emailConfirmed").value(true));
        me(second).andExpect(jsonPath("$.emailConfirmed").value(true));
    }

    /** Inputs: only exactly six ASCII digits are accepted; hostile text is refused before anything is counted. */
    @Test
    void badCodesAreRefusedWithoutCounting() throws Exception {
        LoggedIn in = personWithEmail(address());
        send(in).andExpect(status().isAccepted());
        for (String bad : new String[] {"", "12345", "1234567", "12345a", "1e5123", " 12345", "-12345", "\u0661\u0662\u0663\u0664\u0665\u0666", "123456\n", "<b>12</b>"}) {
            mvc.perform(post("/api/v1/me/email-confirmation/verify").header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"code\":\"" + bad.replace("\n", "\\n") + "\"}")).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/v1/me/email-confirmation/verify").header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        assertThat(owner.queryForObject("select wrong_tries from email_confirmation where member_id = ?", Integer.class, in.member().getId())).isZero();
    }

    @Test
    void noLoginIsRefused() throws Exception {
        mvc.perform(post("/api/v1/me/email-confirmation")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/me/email-confirmation/verify").contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"123456\"}"))
                .andExpect(status().isUnauthorized());
    }

    /** Ten guesses at the same moment still count to five: the sixth and later find a dead code. */
    @Test
    void parallelGuessesAreCountedOneByOne() throws Exception {
        LoggedIn in = personWithEmail(address());
        send(in).andExpect(status().isAccepted());
        String wrong = wrongOf(lastCode());
        ExecutorService pool = Executors.newFixedThreadPool(10);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                Callable<String> call = () -> verify(in, wrong).andReturn().getResponse().getContentAsString();
                results.add(pool.submit(call));
            }
            int wrongAnswers = 0;
            int notValid = 0;
            for (Future<String> f : results) {
                String body = f.get();
                if (body.contains("EMAIL_CODE_WRONG")) {
                    wrongAnswers++;
                } else if (body.contains("EMAIL_CODE_NOT_VALID")) {
                    notValid++;
                }
            }
            assertThat(wrongAnswers).isEqualTo(5);
            assertThat(notValid).isEqualTo(5);
        } finally {
            pool.shutdownNow();
        }
        assertThat(owner.queryForObject("select wrong_tries from email_confirmation where member_id = ?", Integer.class, in.member().getId())).isEqualTo(5);
    }

    /** The test message type of the test profile has an e-mail Channel; used to see what happens to a normal message. */
    private static final class F010Types {
        static final String TEST = com.hsp.notification.config.F010NotificationTypes.TEST_NOTIFICATION;
    }

}
