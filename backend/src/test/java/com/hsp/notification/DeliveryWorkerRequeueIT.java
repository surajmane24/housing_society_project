package com.hsp.notification;

import static org.assertj.core.api.Assertions.assertThat;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * BUG-2 (rework round 3), AC-8.5, R-1: a claimed Delivery whose call never started (no send thread free before the batch's start
 * limit: lease minus twice the wait, here 6 s - 2 x 2 s = 2 s with one thread) goes back to the queue unsent: Queued, lease free, the
 * attempt count back by one, no visible attempt. A later round, or another server, sends it exactly once; nothing is INTERRUPTED.
 */
@TestPropertySource(properties = {"hsp.notification.send-wait=2s", "hsp.notification.lease=6s", "hsp.notification.send-threads=1"})
class DeliveryWorkerRequeueIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired NotificationWorker worker;
    @Autowired TransactionTemplate tx;
    @Autowired @Qualifier("recordingPushSender") RecordingSender push;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        push.reset();
        email.reset();
    }

    @Test
    void callsThatNeverStartedGoBackToTheQueueAndAreSentOnceLater() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        request(society, me, "requeue", 4);
        push.delay(1500);
        nts.process(society);

        // round 1: one thread, 1.5 s per call, start limit 2 s: at most two pushes start, the others go back unsent
        List<Map<String, Object>> first = pushes(me);
        List<Map<String, Object>> waiting = first.stream().filter(r -> "QUEUED".equals(r.get("status"))).toList();
        assertThat(waiting).as("pushes back in the queue after round 1").isNotEmpty();
        assertThat(waiting).allSatisfy(r -> {
            assertThat(r).containsEntry("claimed_until", null).containsEntry("attempt_count", 0).containsEntry("reason", null);
            assertThat(push.callsPerDelivery()).doesNotContainKey((UUID) r.get("id"));
            assertThat(liveAttempts((UUID) r.get("id"))).isEmpty();
        });
        assertThat(first).noneSatisfy(r -> assertThat(r.get("reason")).isEqualTo("INTERRUPTED"));

        drain(society, me);
        assertThat(pushes(me)).hasSize(4).allSatisfy(r -> {
            assertThat(r).containsEntry("status", "SENT").containsEntry("attempt_count", 1);
            assertThat(liveAttempts((UUID) r.get("id"))).singleElement().satisfies(a -> assertThat(a).containsEntry("result", "ACCEPTED"));
        });
        assertThat(push.callsPerDelivery()).hasSize(4);
        assertThat(push.callsPerDelivery().values()).allSatisfy(n -> assertThat(n.get()).isEqualTo(1));
    }

    /** Two servers at once, one send thread, many Deliveries going back to the queue: each is claimed again by one server and sent once. */
    @Test
    void twoServersWithRequeuedDeliveriesSendEachOnce() throws Exception {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        request(society, me, "two-requeue", 6);
        nts.expandOnly(society);
        push.delay(800);

        ExecutorService servers = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> done = new ArrayList<>();
        for (int s = 0; s < 2; s++) {
            done.add(servers.submit(() -> {
                start.await();
                long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
                while (open(me) > 0 && System.nanoTime() < until) {
                    if (SocietyContext.runAs(society, worker::runFor) == 0) {
                        Thread.sleep(50); // the other server holds the rest
                    }
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : done) {
            f.get(2, TimeUnit.MINUTES);
        }
        servers.shutdown();

        assertThat(pushes(me)).hasSize(6).allSatisfy(r -> assertThat(r).containsEntry("status", "SENT").containsEntry("attempt_count", 1));
        assertThat(push.callsPerDelivery()).hasSize(6);
        assertThat(push.callsPerDelivery().values()).allSatisfy(n -> assertThat(n.get()).isEqualTo(1));
        assertThat(owner.queryForObject("select count(*) from delivery_attempt a join delivery d on d.id = a.delivery_id "
                + "where d.recipient_member_id = ? and d.channel = 'PUSH' and a.result = 'ACCEPTED' and a.deleted_at is null", Integer.class, me))
                .isEqualTo(6);
    }

    private void drain(UUID society, UUID member) {
        for (int round = 0; round < 20 && open(member) > 0; round++) {
            nts.process(society);
        }
    }

    private int open(UUID member) {
        Integer n = owner.queryForObject("select count(*) from delivery where recipient_member_id = ? and channel = 'PUSH' "
                + "and status in ('QUEUED', 'HELD')", Integer.class, member);
        return n == null ? 0 : n;
    }

    private void request(UUID society, UUID member, String prefix, int count) {
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            for (int i = 0; i < count; i++) {
                notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(prefix + ":" + i)
                        .recipients(RecipientRule.persons(member)).value("flat", Value.text("R-" + i)).value("amount", Value.omit())
                        .value("when", Value.omit()).value("month", Value.omit()).value("note", Value.omit()).value("kind", Value.omit())
                        .build());
            }
            return null;
        }));
    }

    private List<Map<String, Object>> pushes(UUID member) {
        return owner.queryForList("select id, status, reason, claimed_until, attempt_count::int as attempt_count from delivery "
                + "where recipient_member_id = ? and channel = 'PUSH'", member);
    }

    private List<Map<String, Object>> liveAttempts(UUID delivery) {
        return owner.queryForList("select result, reason from delivery_attempt where delivery_id = ? and deleted_at is null", delivery);
    }
}
