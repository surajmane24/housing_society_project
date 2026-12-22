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
import com.hsp.notification.service.NotificationCleanupJob;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** BR-16 (AC-4.10, AC-13.5, AC-18.4): Inbox items stay 12 months; requests with their Notifications, Deliveries and attempts 90 days. */
class NotificationRetentionIT extends AbstractIntegrationTest {

    @Autowired TestLogin login;
    @Autowired NotificationService notifications;
    @Autowired NotificationTestSupport nts;
    @Autowired NotificationCleanupJob cleanup;
    @Autowired TransactionTemplate tx;
    @Autowired @Qualifier("recordingPushSender") RecordingSender push;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        push.reset();
    }

    private UUID notice(UUID society, UUID member, String key) {
        SocietyContext.runAs(society, () -> tx.execute(s -> notifications.request(NotificationRequest.of(NotificationTestTypes.NOTICE).key(key)
                .recipients(RecipientRule.persons(member)).value("flat", Value.text("R-1")).value("amount", Value.omit()).value("when", Value.omit())
                .value("month", Value.omit()).value("note", Value.omit()).value("kind", Value.omit()).build())));
        return (UUID) nts.request(society, NotificationTestTypes.NOTICE, key).get("id");
    }

    private int count(String sql, Object... args) {
        return owner.queryForObject(sql, Integer.class, args);
    }

    /** AC-4.10: an Inbox item older than 12 months is removed; a younger one stays. */
    @Test
    void inboxAfterTwelveMonths() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        notice(society, me, "keep:old");
        notice(society, me, "keep:young");
        nts.process(society);
        // the requests are recent: only the Inbox item age is moved
        owner.update("update inbox_item set created_at = now() - interval '13 months' where recipient_member_id = ? and title = 'Notice for R-1' "
                + "and notification_id = (select n.id from notification n join notification_request r on r.id = n.request_id where r.request_key = 'keep:old' "
                + "and r.society_id = ?)", me, society);
        owner.update("update inbox_item set created_at = now() - interval '11 months' where recipient_member_id = ? and created_at > now() - interval '1 day'",
                me);
        assertThat(cleanup.run()).isGreaterThanOrEqualTo(1);
        assertThat(count("select count(*) from inbox_item where recipient_member_id = ?", me)).isEqualTo(1);
        assertThat(count("select count(*) from notification where recipient_member_id = ?", me)).as("the log keeps its 90 days").isEqualTo(2);
    }

    /** AC-13.5, AC-18.4: after 90 days the request goes with its Notifications, Deliveries and attempts; the Inbox item stays. */
    @Test
    void logAfterNinetyDays() {
        var admin = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        UUID society = admin.society().getId();
        UUID me = admin.member().getId();
        UUID old = notice(society, me, "log:old");
        nts.process(society);
        UUID pending = notice(society, me, "log:pending");
        owner.update("update notification_request set created_at = now() - interval '91 days' where id in (?, ?)", old, pending);
        cleanup.run();
        assertThat(count("select count(*) from notification_request where id = ?", old)).isZero();
        assertThat(count("select count(*) from notification where request_id = ?", old)).isZero();
        assertThat(count("select count(*) from delivery where recipient_member_id = ?", me)).isZero();
        assertThat(count("select count(*) from delivery_attempt a where not exists (select 1 from delivery d where d.id = a.delivery_id)")).isZero();
        assertThat(count("select count(*) from inbox_item where recipient_member_id = ? and notification_id is null", me))
                .as("the Inbox item stays 12 months without its Notification").isEqualTo(1);
        assertThat(count("select count(*) from notification_request where id = ?", pending)).as("a request not yet processed is kept").isEqualTo(1);
    }
}
