package com.hsp.notification;

import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.notification.api.Channel;
import com.hsp.notification.delivery.DeliveryWorker;
import com.hsp.notification.service.NotificationProcessor;
import com.hsp.notification.service.NotificationWorker;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * TEST ONLY (design 2.1, recipe 2.3 step 6): what a feature test needs to see its notifications. The worker is off in tests, so a
 * test calls {@link #process(UUID)} after its commit, then reads the inbox and the Deliveries (owner connection, read only). Also
 * provides the recording senders for PUSH and EMAIL of slice A.
 */
@Configuration
public class NotificationTestSupport {

    private final JdbcTemplate owner = OwnerJdbc.template();
    private final NotificationWorker worker;
    private final NotificationProcessor processor;
    private final DeliveryWorker deliveries;

    public NotificationTestSupport(NotificationWorker worker, NotificationProcessor processor, DeliveryWorker deliveries) {
        this.worker = worker;
        this.processor = processor;
        this.deliveries = deliveries;
    }

    /** The PUSH Channel of the slice A tests; push tests use {@code PushChannelSender} with {@code RecordingPushSender} instead. */
    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "hsp.notification.push.mode", havingValue = "scripted")
    static RecordingSender recordingPushSender() {
        return new RecordingSender(Channel.PUSH);
    }

    /** The e-mail stand-in of every test except NotificationMailpitIT, which uses the real EmailSender (hsp.notification.email.sender=smtp). */
    @Bean
    @ConditionalOnProperty(name = "hsp.notification.email.sender", havingValue = "recording")
    static RecordingSender recordingEmailSender() {
        return new RecordingSender(Channel.EMAIL);
    }

    /** Processes the society's due requests and sends its due Deliveries now, as the worker does after the commit (awaitProcessed). */
    public int process(UUID society) {
        return SocietyContext.runAs(society, worker::runFor);
    }

    /**
     * Processes like {@link #process(UUID)}, then keeps sending until no Delivery of the member is Queued any more (at most 15 s). A
     * Delivery the background worker claimed at the same moment is skipped by this round and finished by that worker; a test that
     * reads Delivery statuses waits for it here instead of reading a half-done state.
     */
    public void processAndSettle(UUID society, UUID member) {
        process(society);
        long end = System.nanoTime() + 15_000_000_000L;
        while (System.nanoTime() < end) {
            Integer queued = owner.queryForObject("select count(*) from delivery where recipient_member_id = ? and status = 'QUEUED' and next_attempt_at <= now()",
                    Integer.class, member);
            if (queued == null || queued == 0) return;
            sendOnly(society);
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** Only the expansion (Deliveries stay Queued). */
    public int expandOnly(UUID society) {
        return SocietyContext.runAs(society, processor::processDue);
    }

    /** Only the sending. */
    public int sendOnly(UUID society) {
        return SocietyContext.runAs(society, deliveries::sendDue);
    }

    /** Inbox items of a member, newest first: id, type, title, body, read_at, flat_id. */
    public List<Map<String, Object>> inboxOf(UUID member) {
        return owner.queryForList("select id, type, title, body, read_at, flat_id, notification_id from inbox_item "
                + "where recipient_member_id = ? order by created_at desc, id desc", member);
    }

    /** Deliveries of a member: channel, status, reason, attempt_count, title, body. */
    public List<Map<String, Object>> deliveriesOf(UUID member) {
        return owner.queryForList("select id, notification_id, channel, status, reason, attempt_count, title, body, next_attempt_at, "
                + "claimed_until from delivery where recipient_member_id = ? order by created_at, channel", member);
    }

    /** The one Delivery of a member on a Channel (fails when there are several). */
    public Map<String, Object> delivery(UUID member, Channel channel) {
        return owner.queryForMap("select id, status, reason, attempt_count, next_attempt_at, claimed_until, title, body from delivery "
                + "where recipient_member_id = ? and channel = ?", member, channel.name());
    }

    /** Attempts of a Delivery, oldest first. */
    public List<Map<String, Object>> attemptsOf(UUID delivery) {
        return owner.queryForList("select result, reason, started_at, finished_at from delivery_attempt where delivery_id = ? "
                + "order by started_at, created_at", delivery);
    }

    /** Status, failure code and Recipient count of a request. */
    public Map<String, Object> request(UUID society, String type, String key) {
        return owner.queryForMap("select id, status, failure_code, recipient_count from notification_request "
                + "where society_id = ? and type = ? and request_key = ?", society, type, key);
    }
}
