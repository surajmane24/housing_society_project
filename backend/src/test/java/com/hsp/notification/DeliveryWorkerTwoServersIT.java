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
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * AC-8.5, AC-1.3, design 5.3: two servers run the worker at the same time (two threads on the same database, each with its own
 * transactions and claims). 500 requests give exactly 500 Notifications and every Delivery is sent exactly once.
 */
class DeliveryWorkerTwoServersIT extends AbstractIntegrationTest {

    private static final int REQUESTS = 500;

    @Autowired TestLogin login;
    @Autowired NotificationService notifications;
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
    void twoWorkersSendEveryDeliveryExactlyOnce() throws Exception {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        List<NotificationRequest> requests = new ArrayList<>();
        for (int i = 0; i < REQUESTS; i++) {
            requests.add(NotificationRequest.of(NotificationTestTypes.INBOX_ONLY).key("two:" + i).recipients(RecipientRule.persons(admin.member().getId()))
                    .value("flat", Value.text("F-" + i)).build());
            requests.add(NotificationRequest.of(NotificationTestTypes.NOTICE).key("two:" + i).recipients(RecipientRule.persons(admin.member().getId()))
                    .value("flat", Value.text("F-" + i)).value("amount", Value.omit()).value("when", Value.omit()).value("month", Value.omit())
                    .value("note", Value.omit()).value("kind", Value.omit()).build());
        }
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.requestAll(requests)));
        push.delay(2); // calls overlap between the two servers

        ExecutorService servers = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger rounds = new AtomicInteger();
        List<Future<?>> done = new ArrayList<>();
        for (int s = 0; s < 2; s++) {
            done.add(servers.submit(() -> {
                start.await();
                // each "server" keeps going until it finds no more work, as its loop would
                while (SocietyContext.runAs(society, worker::runFor) > 0) {
                    rounds.incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : done) {
            f.get(5, TimeUnit.MINUTES);
        }
        servers.shutdown();

        assertThat(owner.queryForObject("select count(*) from notification where society_id = ?", Integer.class, society)).isEqualTo(2 * REQUESTS);
        assertThat(owner.queryForObject("select count(*) from notification_request where society_id = ? and status = 'DONE' and recipient_count = 1",
                Integer.class, society)).isEqualTo(2 * REQUESTS);
        assertThat(owner.queryForObject("select count(*) from delivery where society_id = ? and channel = 'PUSH' and status = 'SENT'", Integer.class,
                society)).isEqualTo(REQUESTS);
        assertThat(owner.queryForObject("select count(*) from delivery_attempt where society_id = ? and result = 'ACCEPTED'", Integer.class, society))
                .isEqualTo(REQUESTS);
        assertThat(push.callsPerDelivery()).hasSize(REQUESTS);
        assertThat(push.callsPerDelivery().values()).allSatisfy(n -> assertThat(n.get()).isEqualTo(1));
    }
}
