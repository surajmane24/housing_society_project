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
 * BUG-2 (rework round 3), AC-8.2, AC-8.6, R-1: the worker's wait ({@code send-wait}, cut to 2 s here) counts per Delivery from the
 * start of its own call, never from the start of the batch. A slow but working provider loses nothing; a provider that stops
 * answering costs only the Delivery whose call hangs (Failed INTERRUPTED, called once, never again).
 */
@TestPropertySource(properties = "hsp.notification.send-wait=2s")
class DeliveryWorkerWaitIT extends AbstractIntegrationTest {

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

    /** 12 pushes of 1.5 s each on 4 threads (3 waves, 4.5 s in all) with a 2 s wait: all 12 Sent, each called once. */
    @Test
    void aSlowProviderGetsTwelvePushesSentOnceEach() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        request(society, admin.member().getId(), "slow", 12);
        push.delay(1500);
        nts.process(society);

        List<Map<String, Object>> rows = pushes(admin.member().getId());
        assertThat(rows).hasSize(12).allSatisfy(r -> {
            assertThat(r).containsEntry("status", "SENT").containsEntry("reason", null).containsEntry("claimed_until", null)
                    .containsEntry("attempt_count", 1);
            assertThat(nts.attemptsOf((UUID) r.get("id"))).singleElement().satisfies(a -> assertThat(a).containsEntry("result", "ACCEPTED"));
        });
        assertThat(push.calls()).hasSize(12);
        assertThat(push.callsPerDelivery()).hasSize(12);
        assertThat(push.callsPerDelivery().values()).allSatisfy(n -> assertThat(n.get()).isEqualTo(1));
    }

    /** One call hangs (no answer): only that Delivery is Failed INTERRUPTED, called once and never again; the other 7 are Sent once. */
    @Test
    void aHangingCallCostsOnlyItsOwnDeliveryAndIsNeverRetried() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        request(society, admin.member().getId(), "hang", 8);
        push.delay(300);
        push.hangOnce(8000);
        nts.process(society);

        UUID hung = push.hungDelivery();
        assertThat(hung).isNotNull();
        List<Map<String, Object>> rows = pushes(admin.member().getId());
        assertThat(rows).hasSize(8);
        for (Map<String, Object> r : rows) {
            if (hung.equals(r.get("id"))) {
                assertThat(r).containsEntry("status", "FAILED").containsEntry("reason", "INTERRUPTED").containsEntry("claimed_until", null);
                assertThat(nts.attemptsOf(hung)).singleElement().satisfies(a -> assertThat(a).containsEntry("result", "INTERRUPTED"));
            } else {
                assertThat(r).containsEntry("status", "SENT").containsEntry("reason", null);
            }
        }
        // later rounds never call it again (R-1)
        nts.process(society);
        nts.process(society);
        assertThat(push.callsPerDelivery()).hasSize(8);
        assertThat(push.callsPerDelivery().values()).allSatisfy(n -> assertThat(n.get()).isEqualTo(1));
        assertThat(push.calls()).hasSize(8);
    }

    private void request(UUID society, UUID member, String prefix, int count) {
        SocietyContext.runAs(society, () -> tx.execute(s -> {
            for (int i = 0; i < count; i++) {
                notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(prefix + ":" + i)
                        .recipients(RecipientRule.persons(member)).value("flat", Value.text("W-" + i)).value("amount", Value.omit())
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
}
