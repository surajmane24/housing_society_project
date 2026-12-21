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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * TESTER (F-010 round 3): the slice C developer's suspicion about slice A. {@code DeliveryWorker.send} computes the wait limit once
 * per batch ({@code waitUntil}) and has 4 threads, so with a slow provider the Deliveries still waiting in the pool pass the limit
 * before their send ever starts and are marked {@code Failed INTERRUPTED} although nothing was sent (a lost Delivery, never a double).
 * The send-wait is cut to 2 s here so the effect shows with 12 Deliveries of 1.5 s each (3 waves of 4); in production the same
 * happens with 50 Deliveries (batch) when the average call takes more than about 2.4 s (50 / 4 x 2.4 s = 30 s).
 */
@TestPropertySource(properties = "hsp.notification.send-wait=2s")
class DeliveryWorkerWaitTesterIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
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

    @org.junit.jupiter.api.Disabled("BUG-2 (round 3): switch on with the fix; fails today: 8 of 12 Deliveries Failed INTERRUPTED by a provider that answers in 1.5 s")
    @Test
    void aSlowButWorkingProviderLosesNoDeliveryToTheWaitLimit() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        int count = 12;
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            for (int i = 0; i < count; i++) {
                notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key("wait:" + i)
                        .recipients(RecipientRule.persons(admin.member().getId())).value("flat", Value.text("W-" + i))
                        .value("amount", Value.omit()).value("when", Value.omit()).value("month", Value.omit()).value("note", Value.omit())
                        .value("kind", Value.omit()).build());
            }
            return null;
        }));
        push.delay(1500);
        nts.process(society);
        List<Map<String, Object>> rows = owner.queryForList(
                "select id, status, reason from delivery where recipient_member_id = ? and channel = 'PUSH'", admin.member().getId());
        assertThat(rows).hasSize(count);
        long interrupted = rows.stream().filter(r -> "INTERRUPTED".equals(r.get("reason"))).count();
        long neverCalled = rows.stream().filter(r -> "INTERRUPTED".equals(r.get("reason")))
                .filter(r -> !push.callsPerDelivery().containsKey((UUID) r.get("id"))).count();
        // every call here takes 1.5 s, far inside the 10 s limit of one call: a healthy but slow provider must lose nothing
        assertThat(interrupted).as("Deliveries marked Failed INTERRUPTED by a slow but working provider (" + neverCalled
                + " of them were never handed to the sender; " + push.calls().size() + " calls in all, " + count + " Deliveries)").isZero();
        // never a double send, whatever else happens
        assertThat(push.callsPerDelivery().values()).allSatisfy(n -> assertThat(n.get()).isEqualTo(1));
    }
}
