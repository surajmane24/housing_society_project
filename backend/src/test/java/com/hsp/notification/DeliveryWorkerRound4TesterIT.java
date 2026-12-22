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
 * TESTER (F-010 round 4, BUG-2 re-check, R-1): own cases next to the developer's. (1) A hanging call next to slow ones with one send
 * thread and two workers: the hung one is INTERRUPTED once, everything that went back to the queue is sent once. (2) A server stop
 * (the worker thread is interrupted) in the middle of a batch: calls that never started are Queued again unsent, the call that had
 * started keeps its lease; after the lease runs out two workers send what is left once and the started one is INTERRUPTED, never
 * sent again. Provider call count per Delivery is at most 1 everywhere.
 */
@TestPropertySource(properties = {"hsp.notification.send-wait=2s", "hsp.notification.lease=6s", "hsp.notification.send-threads=1"})
class DeliveryWorkerRound4TesterIT extends AbstractIntegrationTest {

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
    void aHangingCallNextToSlowOnesTwoWorkersEveryDeliveryAtMostOnce() throws Exception {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        request(society, me, "r4-hang", 6);
        nts.expandOnly(society);
        push.delay(400);
        push.hangOnce(9000);
        runTwoWorkers(society, me);

        UUID hung = push.hungDelivery();
        assertThat(hung).isNotNull();
        List<Map<String, Object>> rows = pushes(me);
        assertThat(rows).hasSize(6);
        for (Map<String, Object> r : rows) {
            if (hung.equals(r.get("id"))) {
                assertThat(r).containsEntry("status", "FAILED").containsEntry("reason", "INTERRUPTED");
            } else {
                assertThat(r).containsEntry("status", "SENT").containsEntry("reason", null).containsEntry("attempt_count", 1);
            }
        }
        assertThat(push.callsPerDelivery()).hasSize(6);
        assertThat(push.callsPerDelivery().values()).allSatisfy(n -> assertThat(n.get()).isEqualTo(1));
        assertThat(owner.queryForObject("select count(*) from delivery_attempt a join delivery d on d.id = a.delivery_id "
                + "where d.recipient_member_id = ? and d.channel = 'PUSH' and a.deleted_at is null", Integer.class, me)).isEqualTo(6);
    }

    @Test
    void aServerStopInTheMiddleOfABatchThenLeaseExpiryAndTwoWorkers() throws Exception {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        request(society, me, "r4-stop", 6);
        nts.expandOnly(society);
        push.delay(1500);

        Thread server = new Thread(() -> SocietyContext.runAs(society, worker::runFor), "tester-server");
        server.start();
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (push.calls().isEmpty() && System.nanoTime() < until) {
            Thread.sleep(20);
        }
        assertThat(push.calls()).as("a call has started").isNotEmpty();
        server.interrupt(); // the server stops
        server.join(10_000);
        assertThat(server.isAlive()).isFalse();

        List<Map<String, Object>> afterStop = pushes(me);
        long started = afterStop.stream().filter(r -> r.get("claimed_until") != null).count();
        long back = afterStop.stream().filter(r -> "QUEUED".equals(r.get("status")) && r.get("claimed_until") == null).count();
        assertThat(started).as("only the call that had started keeps its lease").isEqualTo(1);
        assertThat(back).as("the five that never started are Queued, lease free").isEqualTo(5);
        assertThat(afterStop).filteredOn(r -> r.get("claimed_until") == null).allSatisfy(r -> {
            assertThat(r).containsEntry("attempt_count", 0);
            assertThat(liveAttempts((UUID) r.get("id"))).isEmpty();
        });

        Thread.sleep(7000); // the lease (6 s) of the started one runs out
        push.delay(100);
        runTwoWorkers(society, me);

        List<Map<String, Object>> rows = pushes(me);
        assertThat(rows).hasSize(6);
        assertThat(rows).filteredOn(r -> "FAILED".equals(r.get("status"))).singleElement()
                .satisfies(r -> assertThat(r).containsEntry("reason", "INTERRUPTED"));
        assertThat(rows).filteredOn(r -> "SENT".equals(r.get("status"))).hasSize(5);
        assertThat(push.callsPerDelivery()).hasSize(6);
        assertThat(push.callsPerDelivery().values()).allSatisfy(n -> assertThat(n.get()).isEqualTo(1));
    }

    private void runTwoWorkers(UUID society, UUID me) throws Exception {
        ExecutorService servers = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> done = new ArrayList<>();
        for (int s = 0; s < 2; s++) {
            done.add(servers.submit(() -> {
                start.await();
                long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
                while (open(me) > 0 && System.nanoTime() < until) {
                    if (SocietyContext.runAs(society, worker::runFor) == 0) {
                        Thread.sleep(50);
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
                        .recipients(RecipientRule.persons(member)).value("flat", Value.text("R4-" + i)).value("amount", Value.omit())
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
