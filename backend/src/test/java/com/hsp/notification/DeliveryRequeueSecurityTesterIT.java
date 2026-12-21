package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mockingDetails;

import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.Value;
import com.hsp.notification.service.NotificationWorker;
import com.hsp.notification.store.NotificationStore;
import com.hsp.notification.store.NotificationStore.ClaimedDelivery;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Security tester, slices B to D: the new {@code NotificationStore.requeueNotStarted} (BUG-2) as the application role. It changes a
 * Delivery only while the caller holds the lease it claimed, only in the society bound to the caller (row-level security), never
 * takes the attempt count below zero, never touches a finished attempt, and only soft-deletes the open attempt row (the role cannot
 * DELETE). Plus the repro of SEC-2 (daily e-mail slot counted for a call that is put back unsent), disabled until fixed.
 */
@TestPropertySource(properties = {"hsp.notification.send-wait=2s", "hsp.notification.lease=6s", "hsp.notification.send-threads=1"})
class DeliveryRequeueSecurityTesterIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired NotificationWorker worker;
    @Autowired NotificationStore store;
    @Autowired TransactionTemplate tx;
    @MockitoSpyBean(name = "recordingPushSender") RecordingSender push;
    @Autowired @org.springframework.beans.factory.annotation.Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        push.reset();
        email.reset();
        clearInvocations(push);
    }

    private void request(UUID society, UUID member, String prefix, int count) {
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            for (int i = 0; i < count; i++) {
                notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(prefix + ":" + i)
                        .recipients(RecipientRule.persons(member)).value("flat", Value.text("SEC-" + i)).value("amount", Value.omit())
                        .value("when", Value.omit()).value("month", Value.omit()).value("note", Value.omit()).value("kind", Value.omit()).build());
            }
            return null;
        }));
    }

    private Map<String, Object> delivery(UUID id) {
        return owner.queryForMap("select status, reason, claimed_until, attempt_count::int as attempt_count from delivery where id = ?", id);
    }

    private List<Map<String, Object>> attempts(UUID delivery) {
        return owner.queryForList("select result, deleted_at from delivery_attempt where delivery_id = ?", delivery);
    }

    @Test
    void requeueChangesADeliveryOnlyForTheServerThatHoldsTheLeaseInItsOwnSociety() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID other = login.active(java.util.Set.of(Role.SOCIETY_ADMIN)).society().getId();
        UUID me = admin.member().getId();
        request(society, me, "sec-requeue", 1);
        nts.expandOnly(society);
        UUID notification = owner.queryForObject("select id from notification where recipient_member_id = ?", UUID.class, me);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Instant lease = now.plusSeconds(120);
        List<ClaimedDelivery> claimed = SocietyContext.runAs(society, () -> tx.execute(s -> store.claimDeliveriesOf(notification, now, lease, "sec")));
        assertThat(claimed).hasSize(1);
        ClaimedDelivery c = claimed.get(0);
        assertThat(delivery(c.id())).containsEntry("attempt_count", 1);

        // another society's server (row-level security) and a server with another lease: refused, nothing changes
        boolean foreign = SocietyContext.runAs(other, () -> tx.execute(s -> store.requeueNotStarted(c.id(), c.attemptId(), lease, now, "evil")));
        boolean wrongLease = SocietyContext.runAs(society, () -> tx.execute(s -> store.requeueNotStarted(c.id(), c.attemptId(), lease.plusSeconds(1), now, "evil")));
        assertThat(foreign).isFalse();
        assertThat(wrongLease).isFalse();
        assertThat(delivery(c.id())).containsEntry("attempt_count", 1).containsEntry("status", "QUEUED");
        assertThat(delivery(c.id()).get("claimed_until")).isNotNull();
        assertThat(attempts(c.id())).singleElement().satisfies(a -> assertThat(a.get("deleted_at")).isNull());

        // the right server: back in the queue, the open attempt soft-deleted (the row stays, hidden), count back to 0
        boolean back = SocietyContext.runAs(society, () -> tx.execute(s -> store.requeueNotStarted(c.id(), c.attemptId(), lease, now, "sec")));
        assertThat(back).isTrue();
        assertThat(delivery(c.id())).containsEntry("attempt_count", 0).containsEntry("claimed_until", null).containsEntry("status", "QUEUED");
        assertThat(attempts(c.id())).singleElement().satisfies(a -> assertThat(a.get("deleted_at")).isNotNull());

        // a second call (a stale server, or the stop handler asking twice) changes nothing and never goes below zero
        boolean again = SocietyContext.runAs(society, () -> tx.execute(s -> store.requeueNotStarted(c.id(), c.attemptId(), lease, now, "sec")));
        assertThat(again).isFalse();
        assertThat(delivery(c.id())).containsEntry("attempt_count", 0);

        // a Delivery that was finished is never put back, even by a server that kept the old lease value
        Instant lease2 = now.plusSeconds(240);
        List<ClaimedDelivery> second = SocietyContext.runAs(society, () -> tx.execute(s -> store.claimDeliveriesOf(notification, now, lease2, "sec")));
        ClaimedDelivery c2 = second.get(0);
        boolean finished = SocietyContext.runAs(society, () -> tx.execute(s -> store.finish(c2.id(), c2.attemptId(), lease2, "ACCEPTED", null,
                NotificationStore.Finish.SENT, null, now, "sec")));
        assertThat(finished).isTrue();
        boolean afterSent = SocietyContext.runAs(society, () -> tx.execute(s -> store.requeueNotStarted(c2.id(), c2.attemptId(), lease2, now, "evil")));
        assertThat(afterSent).isFalse();
        assertThat(delivery(c2.id())).containsEntry("status", "SENT");
        assertThat(attempts(c2.id())).filteredOn(a -> "ACCEPTED".equals(a.get("result"))).singleElement()
                .satisfies(a -> assertThat(a.get("deleted_at")).as("the finished attempt is not hidden").isNull());
    }

    /**
     * SEC-2 (Low), disabled until fixed: the e-mail daily slot is taken in {@code skipBeforeSend}, before the call is handed to a send
     * thread; a call that never starts is put back in the queue and takes a second slot in the next round, so a slow mail server burns
     * the day's limit without sending. Enable it when the slot is taken where the call starts, or given back on requeue.
     */
    @Disabled("SEC-2: daily e-mail slot is counted again for a Delivery that was put back unsent")
    @Test
    void aDeliveryPutBackUnsentDoesNotCountTwiceAgainstTheDailyLimit() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        request(society, me, "sec-slot", 4);
        push.delay(1500);
        nts.process(society);
        for (int i = 0; i < 20 && owner.queryForObject("select count(*) from delivery where recipient_member_id = ? and channel = 'PUSH' "
                + "and status in ('QUEUED','HELD')", Integer.class, me) > 0; i++) {
            nts.process(society);
        }
        int slotsTaken = mockingDetails(push).getInvocations().stream().filter(i -> i.getMethod().getName().equals("skipBeforeSend")).toList().size();
        int calls = push.calls().size();
        assertThat(calls).isEqualTo(4);
        assertThat(slotsTaken).as("one slot per call that was really made").isEqualTo(calls);
    }
}
