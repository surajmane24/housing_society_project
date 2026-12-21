package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.ChannelSender.SendResult;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.store.NotificationStore;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** US-8 (AC-8.1 to AC-8.4, AC-8.7, AC-8.8), design 5.4: statuses, retries, permanent failures, restarts and interrupted sends. */
class DeliveryWorkerIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired NotificationStore store;
    @Autowired TransactionTemplate tx;
    @Autowired MutableClock clock;
    @Autowired @Qualifier("recordingPushSender") RecordingSender push;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        push.reset();
        email.reset();
        clock.reset();
    }

    private void notify(UUID society, Member m, String key) {
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(key)
                .recipients(RecipientRule.persons(m.getId())).value("flat", Value.text("C-303")).value("amount", Value.omit())
                .value("when", Value.omit()).value("month", Value.omit()).value("note", Value.omit()).value("kind", Value.omit()).build())));
    }

    private Map<String, Object> pushOf(Member m) {
        return nts.delivery(m.getId(), Channel.PUSH);
    }

    private static String reasonsOf(List<Map<String, Object>> attempts) {
        return attempts.stream().map(a -> a.get("result") + "/" + a.get("reason")).toList().toString();
    }

    /** AC-8.1: Sent, and Skipped with the reasons Not set up, Off by you, No confirmed e-mail, No phone, Person no longer active. */
    @Test
    void statusesAndReasons() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        Member sent = w.person("Sia Sent", Role.OWNER);
        w.confirmedEmail(sent, "sia@example.com");
        Member off = w.person("Om Off", Role.OWNER);
        w.preference(off, NotificationTestTypes.CATEGORY, "PUSH", false);
        Member noDevice = w.person("Nia NoDevice", Role.OWNER);
        push.cannotReach(noDevice.getId());
        Member leaves = w.person("Lee Leaves", Role.OWNER);
        notify(w.society, sent, "test:a");
        notify(w.society, off, "test:b");
        notify(w.society, noDevice, "test:c");
        notify(w.society, leaves, "test:d");
        email.setUp(false);
        nts.expandOnly(w.society);
        w.setStatus(leaves, MemberStatus.DEACTIVATED);
        nts.sendOnly(w.society);

        assertThat(pushOf(sent).get("status")).isEqualTo("SENT");
        assertThat(nts.delivery(sent.getId(), Channel.EMAIL)).containsEntry("status", "SKIPPED").containsEntry("reason", "NOT_SET_UP");
        assertThat(pushOf(off)).containsEntry("status", "SKIPPED").containsEntry("reason", "OFF_BY_YOU");
        assertThat(pushOf(noDevice)).containsEntry("status", "SKIPPED").containsEntry("reason", "NO_DEVICE");
        assertThat(pushOf(leaves)).containsEntry("status", "SKIPPED").containsEntry("reason", "PERSON_NOT_ACTIVE");
        assertThat(nts.attemptsOf((UUID) pushOf(leaves).get("id"))).singleElement()
                .satisfies(a -> assertThat(a).containsEntry("result", "NOT_SENT").containsEntry("reason", "PERSON_NOT_ACTIVE"));
        assertThat(push.calls()).extracting(m -> m.memberId()).containsExactly(sent.getId());
        email.setUp(true);
        w.confirmedEmail(off, "om@example.com");
        notify(w.society, off, "test:e");
        nts.process(w.society);
        assertThat(nts.deliveriesOf(off.getId())).filteredOn(d -> d.get("channel").equals("EMAIL"))
                .extracting(d -> d.get("status")).as("Off only for push").contains("SENT");
    }

    /** AC-8.2: a passing failure is tried again after 1, 5 and 30 minutes; after the 4th attempt the Delivery is Failed. */
    @Test
    void retriesAfter1_5_30ThenFailed() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        push.answer(SendResult.temporary(DeliveryReason.TIMEOUT), SendResult.temporary(DeliveryReason.NO_CONNECTION),
                SendResult.temporary(DeliveryReason.PROVIDER_BUSY), SendResult.temporary(DeliveryReason.TIMEOUT));
        notify(society, admin.member(), "test:retry");
        UUID me = admin.member().getId();
        nts.process(society);
        Map<String, Object> d = nts.delivery(me, Channel.PUSH);
        assertThat(d.get("status")).isEqualTo("QUEUED");
        assertThat(d.get("claimed_until")).isNull();
        Instant first = ((Timestamp) d.get("next_attempt_at")).toInstant();
        assertThat(Duration.between(clock.instant(), first)).isBetween(Duration.ofSeconds(50), Duration.ofSeconds(61));
        nts.process(society);
        assertThat(push.calls()).as("not before its time").hasSize(1);
        for (Duration wait : List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30))) {
            clock.advance(wait.plusSeconds(1));
            nts.process(society);
        }
        d = nts.delivery(me, Channel.PUSH);
        assertThat(d).containsEntry("status", "FAILED").containsEntry("reason", "TIMEOUT");
        assertThat(((Number) d.get("attempt_count")).intValue()).isEqualTo(4);
        assertThat(reasonsOf(nts.attemptsOf((UUID) d.get("id")))).isEqualTo(
                "[TEMPORARY_FAILURE/TIMEOUT, TEMPORARY_FAILURE/NO_CONNECTION, TEMPORARY_FAILURE/PROVIDER_BUSY, TEMPORARY_FAILURE/TIMEOUT]");
        clock.advance(Duration.ofHours(2));
        nts.process(society);
        assertThat(push.calls()).hasSize(4);
    }

    /** AC-8.3: a permanent failure is not tried again; an exception of the sender counts as permanent (never sent twice). */
    @Test
    void permanentFailureNoRetry() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        push.answer(SendResult.permanent(DeliveryReason.DEVICE_NOT_REGISTERED));
        email.failWith(new IllegalStateException("provider library bug"));
        owner.update("update person set email = 'p@example.com', email_confirmed_at = now() where id = ?", admin.person().getId());
        notify(society, admin.member(), "test:perm");
        nts.process(society);
        clock.advance(Duration.ofHours(1));
        nts.process(society);
        UUID me = admin.member().getId();
        assertThat(nts.delivery(me, Channel.PUSH)).containsEntry("status", "FAILED").containsEntry("reason", "DEVICE_NOT_REGISTERED");
        assertThat(nts.delivery(me, Channel.EMAIL)).containsEntry("status", "FAILED").containsEntry("reason", "PROVIDER_ERROR");
        assertThat(push.calls()).hasSize(1);
        assertThat(email.calls()).hasSize(1);
    }

    /**
     * AC-8.4, R-1: after a restart, Queued Deliveries go out; one whose server stopped during the provider call (open attempt, lease
     * ran out) is Failed Interrupted and never sent again, by any server.
     */
    @Test
    void afterRestartQueuedGoOutInterruptedNever() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        notify(society, admin.member(), "test:crash");
        notify(society, admin.member(), "test:waiting");
        nts.expandOnly(society);
        // "server A" claims the first Delivery and stops before the provider answers
        UUID crashed = owner.queryForObject("select d.id from delivery d join notification n on n.id = d.notification_id join notification_request r "
                + "on r.id = n.request_id where r.request_key = 'test:crash' and r.society_id = ? and d.channel = 'PUSH'", UUID.class, society);
        Instant now = clock.instant();
        SocietyContext.runAs(society, () -> tx.execute(s -> store.claimDeliveriesOf(
                owner.queryForObject("select notification_id from delivery where id = ?", UUID.class, crashed), now,
                now.plus(Duration.ofMinutes(2)).truncatedTo(ChronoUnit.MICROS), "server-a")));
        // "server B" starts: the waiting one goes out, the claimed one is left alone while its lease runs
        nts.sendOnly(society);
        assertThat(push.calls()).hasSize(1);
        assertThat(owner.queryForObject("select status from delivery where id = ?", String.class, crashed)).isEqualTo("QUEUED");
        clock.advance(Duration.ofMinutes(3));
        nts.sendOnly(society);
        assertThat(owner.queryForMap("select status, reason, claimed_until from delivery where id = ?", crashed))
                .containsEntry("status", "FAILED").containsEntry("reason", "INTERRUPTED").containsEntry("claimed_until", null);
        assertThat(nts.attemptsOf(crashed)).singleElement().satisfies(a -> assertThat(a).containsEntry("result", "INTERRUPTED"));
        clock.advance(Duration.ofHours(1));
        nts.process(society);
        assertThat(push.calls()).as("never sent").hasSize(1);
        assertThat(nts.deliveriesOf(me)).filteredOn(d -> d.get("channel").equals("PUSH")).extracting(d -> d.get("status"))
                .containsExactlyInAnyOrder("SENT", "FAILED");
    }

    /** AC-8.7: an attempt row holds when, result and reason; no text, no address, no token. */
    @Test
    void attemptHasNoTextAddressOrToken() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        owner.update("update person set email = 'secret.address@example.com', email_confirmed_at = now() where id = ?", admin.person().getId());
        notify(society, admin.member(), "test:attempt");
        nts.process(society);
        List<String> rows = owner.queryForList("select row_to_json(a)::text from delivery_attempt a join delivery d on d.id = a.delivery_id "
                + "where d.recipient_member_id = ?", String.class, admin.member().getId());
        assertThat(rows).hasSize(2).allSatisfy(r -> assertThat(r).doesNotContain("C-303", "Notice", "secret.address", "example.com"));
        List<String> columns = owner.queryForList("select column_name from information_schema.columns where table_name = 'delivery_attempt'",
                String.class);
        assertThat(columns).doesNotContain("title", "body", "address", "token", "address_masked");
    }

    /** AC-8.8: push and e-mail failing never touch the Inbox item. */
    @Test
    void inboxStaysWhenBothFail() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        owner.update("update person set email = 'x@example.com', email_confirmed_at = now() where id = ?", admin.person().getId());
        push.answer(SendResult.permanent(DeliveryReason.PROVIDER_ERROR));
        email.answer(SendResult.permanent(DeliveryReason.ADDRESS_REFUSED));
        notify(society, admin.member(), "test:inbox");
        nts.process(society);
        UUID me = admin.member().getId();
        assertThat(nts.deliveriesOf(me)).extracting(d -> d.get("status")).containsOnly("FAILED");
        assertThat(nts.inboxOf(me)).singleElement().satisfies(i -> {
            assertThat(i.get("title")).isEqualTo("Notice for C-303");
            assertThat(i.get("read_at")).isNull();
        });
    }
}
