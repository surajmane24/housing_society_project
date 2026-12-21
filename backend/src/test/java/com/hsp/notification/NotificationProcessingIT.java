package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.Recipient;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.SourceKinds;
import com.hsp.notification.api.Value;
import com.hsp.people.entity.Member;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * US-1 (AC-1.1, AC-1.3, AC-1.4), AC-2.2, AC-3.5, design 5.2 steps 3 to 5: after the commit, each request becomes exactly one
 * Notification per Recipient with its Inbox item and its Deliveries; a Template error fails only that request.
 */
@ExtendWith(OutputCaptureExtension.class)
class NotificationProcessingIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired MockMvc mvc;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired com.hsp.notification.service.NotificationWorker worker;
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

    private <T> T inTx(UUID society, Supplier<T> action) {
        return SocietyContext.runAs(society, () -> tx.execute(s -> action.get()));
    }

    private static NotificationRequest.Builder notice(String key, RecipientRule rule) {
        return NotificationRequest.of(NotificationTestTypes.NOTICE).key(key).recipients(rule)
                .value("flat", Value.text("A-101")).value("amount", Value.money(new BigDecimal("123456.5")))
                .value("when", Value.date(LocalDate.of(2026, 12, 16))).value("month", Value.month(YearMonth.of(2026, 12)))
                .value("note", Value.multiLineText("line one\nline two")).value("kind", Value.label("test.kind.ONE"));
    }

    private int notificationsOf(UUID requestId) {
        return owner.queryForObject("select count(*) from notification where request_id = ?", Integer.class, requestId);
    }

    /** AC-1.1: owner and tenant each get one Notification, one Inbox item and one Delivery per external Channel, after the commit. */
    @Test
    void oneNotificationPerRecipientWithInboxAndDeliveries() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID flat = w.flat("101");
        Member o = w.person("Olga Owner", Role.OWNER);
        Member t = w.person("Tara Tenant", Role.TENANT);
        w.owner(flat, o);
        w.tenant(flat, t, "2025-01-01");
        w.confirmedEmail(o, "olga@example.com");
        w.language(t, "hi");
        String key = "test:" + UUID.randomUUID();
        inTx(w.society, () -> notifications.request(notice(key, RecipientRule.flatResidents(flat, LinkRelation.OWNER, LinkRelation.TENANT))
                .flat(flat).source(Source.of(SourceKinds.BILL, UUID.randomUUID())).build()));
        assertThat(nts.inboxOf(o.getId())).as("nothing before the worker").isEmpty();

        nts.process(w.society);

        Map<String, Object> request = nts.request(w.society, NotificationTestTypes.NOTICE, key);
        assertThat(request.get("status")).isEqualTo("DONE");
        assertThat(request.get("recipient_count")).isEqualTo(2);
        assertThat(notificationsOf((UUID) request.get("id"))).isEqualTo(2);
        List<Map<String, Object>> inbox = nts.inboxOf(o.getId());
        assertThat(inbox).hasSize(1);
        assertThat(inbox.getFirst().get("title")).isEqualTo("Notice for A-101");
        assertThat(inbox.getFirst().get("body")).isEqualTo("Flat A-101 has a notice.\nAmount ₹1,23,456.50.\nDate 16-Dec-2026, month Dec 2026."
                + "\nNote: line one\nline two (kind one in English)");
        assertThat(inbox.getFirst().get("flat_id")).isEqualTo(flat);
        assertThat(nts.inboxOf(t.getId())).hasSize(1);
        assertThat(nts.inboxOf(t.getId()).getFirst().get("body").toString()).as("Hindi label, English text where no Hindi Template")
                .endsWith("(प्रकार एक)");
        assertThat(nts.delivery(o.getId(), Channel.PUSH).get("status")).isEqualTo("SENT");
        assertThat(nts.delivery(o.getId(), Channel.EMAIL).get("status")).isEqualTo("SENT");
        assertThat(nts.delivery(t.getId(), Channel.PUSH).get("status")).isEqualTo("SENT");
        assertThat(nts.delivery(t.getId(), Channel.EMAIL)).containsEntry("status", "SKIPPED").containsEntry("reason", "NO_CONFIRMED_EMAIL");
        assertThat(push.callsFor(o.getId())).singleElement().satisfies(m -> {
            assertThat(m.inboxItemId()).isEqualTo(inbox.getFirst().get("id"));
            assertThat(m.title()).isEqualTo("Notice for A-101");
            assertThat(m.body()).doesNotContain("\n").contains("Note: line one line two");
        });
        assertThat(nts.process(w.society)).as("a second round finds nothing").isZero();
        assertThat(push.calls()).hasSize(2);
    }

    /** AC-1.3: the same key again, before or after processing, never gives a second Notification. */
    @Test
    void sameKeyTwiceGivesOneNotificationEach() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        String key = "test:" + UUID.randomUUID();
        RecipientRule me = RecipientRule.persons(admin.member().getId());
        inTx(society, () -> notifications.request(notice(key, me).build()));
        nts.process(society);
        assertThat(inTx(society, () -> notifications.request(notice(key, me).build()))).isFalse();
        nts.process(society);
        assertThat(notificationsOf((UUID) nts.request(society, NotificationTestTypes.NOTICE, key).get("id"))).isEqualTo(1);
        assertThat(nts.inboxOf(admin.member().getId())).hasSize(1);
        assertThat(push.calls()).hasSize(1);
    }

    /** AC-1.4, AC-2.4: a Template error fails only that request; the caller's other work is kept; the log names type and Source, no text. */
    @Test
    void brokenTemplateKeepsFeatureChangeAndLogsTypeAndSource(CapturedOutput output) {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID source = UUID.randomUUID();
        String key = "test:" + UUID.randomUUID();
        RecipientRule me = RecipientRule.persons(admin.member().getId());
        inTx(society, () -> {
            notifications.request(NotificationRequest.of(NotificationTestTypes.BROKEN).key(key).recipients(me)
                    .source(Source.of(SourceKinds.PAYMENT, source)).build());
            return notifications.request(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key(key).recipients(me)
                    .value("flat", Value.text("B-202")).build());
        });
        nts.process(society);
        Map<String, Object> broken = nts.request(society, NotificationTestTypes.BROKEN, key);
        assertThat(broken).containsEntry("status", "FAILED").containsEntry("failure_code", "TEMPLATE_ERROR");
        assertThat(notificationsOf((UUID) broken.get("id"))).isZero();
        assertThat(nts.request(society, NotificationTestTypes.INBOX_ONLY, key).get("status")).isEqualTo("DONE");
        assertThat(nts.inboxOf(admin.member().getId())).singleElement().satisfies(i -> assertThat(i.get("title")).isEqualTo("Inbox only for B-202"));
        assertThat(output.getAll()).contains("template error, type TEST_BROKEN, source PAYMENT " + source).contains(broken.get("id").toString())
                .doesNotContain("Hello");
    }

    /** Design 5.2 step 3: requestNow expands in the caller's transaction and answers the Recipients; the same key gives the same answer. */
    @Test
    void requestNowAnswersTheRecipientsAndTheSameKeyTheSameAnswer() throws Exception {
        NotificationWorld w = new NotificationWorld(login, mvc);
        UUID flat = w.flat("102");
        Member o = w.person("Omar Owner", Role.OWNER);
        w.owner(flat, o);
        String key = "test:" + UUID.randomUUID();
        RecipientRule rule = RecipientRule.flatResidents(flat, LinkRelation.OWNER, LinkRelation.TENANT);
        List<Recipient> first = inTx(w.society, () -> {
            List<Recipient> r = notifications.requestNow(notice(key, rule).build());
            assertThat(nts.inboxOf(o.getId())).as("not committed yet").isEmpty();
            return r;
        });
        assertThat(first).extracting(Recipient::memberId).containsExactly(o.getId());
        assertThat(nts.request(w.society, NotificationTestTypes.NOTICE, key).get("status")).isEqualTo("DONE");
        assertThat(nts.inboxOf(o.getId())).hasSize(1);
        assertThat(nts.delivery(o.getId(), Channel.PUSH).get("status")).as("sent by the worker after the commit").isEqualTo("QUEUED");
        List<Recipient> again = inTx(w.society, () -> notifications.requestNow(notice(key, rule).build()));
        assertThat(again).extracting(Recipient::memberId).containsExactly(o.getId());
        assertThat(nts.inboxOf(o.getId())).hasSize(1);
        nts.process(w.society);
        assertThat(nts.delivery(o.getId(), Channel.PUSH).get("status")).isEqualTo("SENT");
    }

    /** AC-1.2 with requestNow: a rollback after the expansion leaves nothing. */
    @Test
    void requestNowRolledBackLeavesNothing() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        String key = "test:" + UUID.randomUUID();
        try {
            inTx(society, () -> {
                notifications.requestNow(notice(key, RecipientRule.persons(admin.member().getId())).build());
                throw new IllegalStateException("the feature fails");
            });
        } catch (IllegalStateException expected) {
            // the feature's change and the request go together
        }
        assertThat(owner.queryForObject("select count(*) from notification_request where request_key = ?", Integer.class, key)).isZero();
        assertThat(nts.inboxOf(admin.member().getId())).isEmpty();
    }

    /** notBefore: the request waits for its time. */
    @Test
    void notBeforeWaitsForItsTime() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        String key = "test:" + UUID.randomUUID();
        inTx(society, () -> notifications.request(notice(key, RecipientRule.persons(admin.member().getId()))
                .notBefore(clock.instant().plus(Duration.ofHours(1))).build()));
        nts.process(society);
        assertThat(nts.request(society, NotificationTestTypes.NOTICE, key).get("status")).isEqualTo("PENDING");
        clock.advance(Duration.ofMinutes(61));
        nts.process(society);
        assertThat(nts.request(society, NotificationTestTypes.NOTICE, key).get("status")).isEqualTo("DONE");
        assertThat(push.calls()).hasSize(1);
    }

    /** AC-3.5: a Value with control characters is cleaned, one warning per Placeholder, without the text. */
    @Test
    void unsafeValueIsCleanedWithOneWarningWithoutTheText(CapturedOutput output) {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        String key = "test:" + UUID.randomUUID();
        inTx(society, () -> notifications.request(notice(key, RecipientRule.persons(admin.member().getId()))
                .value("note", Value.multiLineText("secretword\u202Eevil")).build()));
        nts.process(society);
        assertThat(nts.inboxOf(admin.member().getId()).getFirst().get("body").toString()).contains("Note: secretwordevil (");
        String log = output.getAll();
        assertThat(log.split("the Value of note had characters that were removed", -1)).hasSize(2);
        assertThat(log).doesNotContain("secretword");
    }

    /** Design 5.3: the worker round finds the society through the narrow function and works inside it. */
    @Test
    void theWorkerRoundFindsTheSocietyWithWork() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        String key = "test:" + UUID.randomUUID();
        inTx(society, () -> notifications.request(notice(key, RecipientRule.persons(admin.member().getId())).build()));
        assertThat(worker.runOnce()).isGreaterThanOrEqualTo(2);
        assertThat(nts.request(society, NotificationTestTypes.NOTICE, key).get("status")).isEqualTo("DONE");
        assertThat(nts.delivery(admin.member().getId(), Channel.PUSH).get("status")).isEqualTo("SENT");
    }
}
