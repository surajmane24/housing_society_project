package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.time.BusinessTime;
import com.hsp.flat.FlatApi;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.Value;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.people.entity.Member;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Slice E, T-E0b, SEC-5 (Manager ruling B4 c) with the real e-mail sender and a slow but working mail server: the daily e-mail slot
 * ({@code mail_daily_count}, F-025) is taken only for a call that really started. One send thread and a short lease make some calls of a
 * round wait too long for a thread, so they go back to the queue unsent (BUG-2); each is sent once later and takes exactly one slot.
 * Also the second caller of {@code skipBeforeSend}, the dispatcher of the e-mail code: one slot for its one call.
 */
class EmailDailySlotIT extends AbstractIntegrationTest {

    static final FakeSmtpServer SMTP = new FakeSmtpServer();

    static {
        try {
            SMTP.start();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void mail(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", () -> "localhost");
        registry.add("spring.mail.port", SMTP::port);
        registry.add("spring.mail.properties.mail.smtp.timeout", () -> "5000");
        registry.add("spring.mail.properties.mail.smtp.connectiontimeout", () -> "5000");
        registry.add("hsp.notification.email.sender", () -> "smtp");
        registry.add("hsp.notification.send-threads", () -> "1");
        registry.add("hsp.notification.send-wait", () -> "2s");
        registry.add("hsp.notification.lease", () -> "6s");
    }

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    @Autowired TestSourceGate gate;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void reset() {
        clock.reset();
        SMTP.mode(FakeSmtpServer.AfterData.ACCEPT);
        SMTP.acceptDelay(0);
    }

    @AfterAll
    static void stopServer() throws IOException {
        SMTP.stop();
    }

    private int slotsToday() {
        LocalDate today = BusinessTime.today(clock);
        Integer n = owner.query("select sent from mail_daily_count where day = ? and mail_class = 'ACCOUNT' and scope_id = '00000000-0000-0000-0000-000000000000'", rs -> rs.next() ? rs.getInt(1) : 0, today);
        return n == null ? 0 : n;
    }

    @Test
    void aSlowMailServerTakesOneSlotPerEMailReallySent() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        List<Member> people = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Member m = w.person("Slow Mail " + i, Role.OWNER);
            w.confirmedEmail(m, "slow.mail." + i + "." + UUID.randomUUID().toString().substring(0, 6) + "@example.com");
            people.add(m);
        }
        SMTP.acceptDelay(1500);
        int slots = slotsToday();
        int accepted = SMTP.accepted();
        SocietyContext.runAs(w.society, () -> tx.execute(s -> {
            for (Member m : people) {
                notifications.request(NotificationRequest.of(F010NotificationTypes.TEST_NOTIFICATION).key("slot:" + UUID.randomUUID())
                        .recipients(RecipientRule.persons(m.getId())).build());
            }
            return null;
        }));
        int laterRounds = 0;
        for (int round = 0; round < 20; round++) {
            nts.process(w.society);
            Integer waiting = owner.queryForObject("select count(*) from delivery where society_id = ? and channel = 'EMAIL' and status in ('QUEUED','HELD')",
                    Integer.class, w.society);
            if (waiting == null || waiting == 0) {
                break;
            }
            laterRounds++;
        }
        assertThat(laterRounds).as("the slow server made some calls wait for a later round").isPositive();
        for (Member m : people) {
            assertThat(nts.delivery(m.getId(), Channel.EMAIL)).containsEntry("status", "SENT").containsEntry("attempt_count", 1);
        }
        assertThat(SMTP.accepted() - accepted).as("each e-mail once").isEqualTo(6);
        assertThat(slotsToday() - slots).as("one daily slot per e-mail really sent, none for a call put back unsent").isEqualTo(6);
    }

    /** The other caller, the dispatcher of the e-mail code (requestNow): the slot is taken right before its one call. */
    @Test
    void theCodeEMailTakesOneSlot() throws Exception {
        var in = login.active(Set.of(Role.OWNER));
        owner.update("update person set email = ?, email_confirmed_at = null where id = ?", "code.slot." + UUID.randomUUID().toString().substring(0, 6)
                + "@example.com", in.person().getId());
        int slots = slotsToday();
        int accepted = SMTP.accepted();
        new FlatApi(mvc).post(in, "/api/v1/me/email-confirmation", "").andExpect(status().isAccepted());
        assertThat(SMTP.accepted() - accepted).isEqualTo(1);
        assertThat(slotsToday() - slots).isEqualTo(1);
    }

    private int slots(String mailClass, LocalDate day) {
        return owner.queryForObject("select coalesce(sum(sent), 0) from mail_daily_count where day = ? and mail_class = ? and scope_id = '00000000-0000-0000-0000-000000000000'",
                Integer.class, day, mailClass);
    }

    private void ask(NotificationWorld w, Member m, boolean account, Source source) {
        NotificationRequest.Builder request = NotificationRequest.of(account ? F010NotificationTypes.TEST_NOTIFICATION : NotificationTestTypes.NOTICE).key("slot:" + UUID.randomUUID())
                .recipients(RecipientRule.persons(m.getId()));
        if (!account) {
            request.value("flat", Value.text("R-1"));
            List.of("amount", "when", "month", "note", "kind").forEach(name -> request.value(name, Value.omit()));
        }
        if (source != null) {
            request.source(source);
        }
        SocietyContext.runAs(w.society, () -> tx.execute(s -> notifications.request(request.build())));
    }

    /** B-114 (AC-B114.1, .3): the mail server answers "later" at every try, also after midnight: four tries as before, one place, of the day of the first one. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aMessageHasOneSlotHoweverManyTriesItNeeds(boolean account) throws Exception {
        String mailClass = account ? "ACCOUNT" : "OTHER";
        clock.setToday(LocalDate.of(2027, 9, account ? 6 : 13));
        LocalDate day = BusinessTime.today(clock);
        clock.advance(Duration.ofHours(11).plusMinutes(50)); // 23:50: two tries today, two tomorrow
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member never = w.person("Never Taken", Role.OWNER);
        Member later = w.person("Later Taken", Role.OWNER);
        w.confirmedEmail(never, "never." + UUID.randomUUID() + "@example.com");
        w.confirmedEmail(later, "later." + UUID.randomUUID() + "@example.com");
        SMTP.mode(FakeSmtpServer.AfterData.BUSY);
        ask(w, never, account, null);
        ask(w, later, account, null);
        for (int minutes : new int[] {0, 1, 5}) {
            clock.advance(Duration.ofMinutes(minutes).plusSeconds(5));
            nts.process(w.society);
        }
        assertThat(slots(mailClass, day)).isEqualTo(2);
        clock.advance(Duration.ofMinutes(31));
        assertThat(BusinessTime.today(clock)).isEqualTo(day.plusDays(1));
        owner.update("update delivery set next_attempt_at = next_attempt_at + interval '1 hour' where recipient_member_id = ? and channel = 'EMAIL'", later.getId());
        nts.process(w.society);
        SMTP.mode(FakeSmtpServer.AfterData.ACCEPT);
        clock.advance(Duration.ofHours(1));
        nts.process(w.society);
        assertThat(nts.delivery(never.getId(), Channel.EMAIL)).containsEntry("status", "FAILED").containsEntry("attempt_count", 4);
        assertThat(nts.delivery(later.getId(), Channel.EMAIL)).containsEntry("status", "SENT").containsEntry("attempt_count", 4);
        assertThat(slots(mailClass, day)).as("one for each message").isEqualTo(2);
        assertThat(slots(mailClass, day.plusDays(1))).as("none for a later try").isZero();
    }

    /** B-114: a round that could not ask whether the message is still wanted sent nothing. The first try that asks the mail server takes the place, whatever its number. */
    @Test
    void aRoundThatSentNothingTakesNoSlotAndTheNextOneDoes() throws Exception {
        clock.setToday(LocalDate.of(2027, 9, 20));
        LocalDate day = BusinessTime.today(clock);
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member m = w.person("Gated Person", Role.OWNER);
        w.confirmedEmail(m, "gated." + UUID.randomUUID() + "@example.com");
        gate.broken(true);
        try {
            ask(w, m, true, Source.of(TestSourceGate.KIND, UUID.randomUUID()));
            nts.process(w.society);
            assertThat(slots("ACCOUNT", day)).isZero();
        } finally {
            gate.reset();
        }
        clock.advance(Duration.ofMinutes(2));
        nts.process(w.society);
        assertThat(nts.delivery(m.getId(), Channel.EMAIL)).containsEntry("status", "SENT").containsEntry("attempt_count", 2);
        assertThat(slots("ACCOUNT", day)).isEqualTo(1);
    }
}
