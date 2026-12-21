package com.hsp.notification.service;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.DeliveryStatus;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.delivery.DeliveryWorker;
import com.hsp.notification.dto.TestNotificationResult;
import com.hsp.notification.dto.TestNotificationResult.TestChannelResult;
import com.hsp.notification.dto.TestNotificationResult.TestStatus;
import com.hsp.notification.entity.Delivery;
import com.hsp.notification.entity.Notification;
import com.hsp.notification.entity.NotificationRequestRecord;
import com.hsp.notification.repository.DeliveryRepository;
import com.hsp.notification.repository.NotificationRepository;
import com.hsp.notification.repository.NotificationRequestRepository;
import com.hsp.notification.store.NotificationStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * US-12, design 5.12 (N10): "Send me a test message". At most 3 an hour per person (BR-13; counted from the requests this person
 * made, under the person's lock). The request is expanded in the same transaction ({@code requestNow}, R-10) and committed; then the
 * Deliveries are sent right here, in the request thread, so the answer can say per Channel "Sent" or "Not sent" with the reason
 * (AC-12.2). The Category "Account" is mandatory, so the person's switches and quiet hours do not apply (AC-12.1). A Delivery that
 * a background worker already took is awaited for at most 12 seconds and then answered as it stands.
 */
@Service
public class TestNotificationService {

    static final int LIMIT = 3;
    static final Duration WINDOW = Duration.ofHours(1);
    static final Duration WAIT = Duration.ofSeconds(12);

    private final NotificationService notifications;
    private final NotificationRequestRepository requests;
    private final NotificationRepository notificationRows;
    private final DeliveryRepository deliveryRows;
    private final NotificationStore store;
    private final DeliveryWorker deliveries;
    private final AdvisoryLock lock;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;
    private final Clock clock;

    public TestNotificationService(NotificationService notifications, NotificationRequestRepository requests, NotificationRepository notificationRows,
            DeliveryRepository deliveryRows, NotificationStore store, DeliveryWorker deliveries, AdvisoryLock lock,
            PlatformTransactionManager transactions, Clock clock) {
        this.notifications = notifications;
        this.requests = requests;
        this.notificationRows = notificationRows;
        this.deliveryRows = deliveryRows;
        this.store = store;
        this.deliveries = deliveries;
        this.lock = lock;
        this.tx = new TransactionTemplate(transactions);
        this.readTx = new TransactionTemplate(transactions);
        this.readTx.setReadOnly(true);
        this.clock = clock;
    }

    public TestNotificationResult send(CurrentUser caller) {
        String key = "test:" + UUID.randomUUID();
        UUID notificationId = tx.execute(s -> {
            lock.lock("notify-member:" + caller.memberId());
            Instant now = clock.instant();
            List<Instant> recent = requests.findByTypeAndRequestedByMemberIdAndCreatedAtAfter(F010NotificationTypes.TEST_NOTIFICATION, caller.memberId(), now.minus(WINDOW)).stream()
                    .map(NotificationRequestRecord::getCreatedAt).filter(at -> at.isAfter(now.minus(WINDOW))).sorted().toList();
            if (recent.size() >= LIMIT) {
                Instant retryAt = recent.get(recent.size() - LIMIT).plus(WINDOW);
                throw new HspException(ErrorCode.RATE_LIMITED, "Test message limit reached")
                        .with("retryAt", retryAt.toString()).with("retryAfterSeconds", Math.max(1, Duration.between(now, retryAt).toSeconds()));
            }
            notifications.requestNow(NotificationRequest.of(F010NotificationTypes.TEST_NOTIFICATION).key(key)
                    .recipients(RecipientRule.persons(caller.memberId())).requestedBy(caller.memberId()).build());
            UUID request = store.requestId(F010NotificationTypes.TEST_NOTIFICATION, key).orElseThrow();
            return notificationRows.findByRequestId(request).stream().findFirst().map(Notification::getId).orElse(null);
        });
        if (notificationId == null) {
            // nobody to send to (the caller is not an active member any more): nothing was made
            return new TestNotificationResult(List.of());
        }
        deliveries.sendNow(notificationId);
        return new TestNotificationResult(answer(notificationId));
    }

    /** Waits for Deliveries a worker holds (at most 12 s), then reads what became of each Channel. */
    private List<TestChannelResult> answer(UUID notificationId) {
        long until = System.nanoTime() + WAIT.toNanos();
        List<Delivery> rows = readTx.execute(s -> deliveryRows.findByNotificationId(notificationId));
        while (rows != null && rows.stream().anyMatch(d -> d.getStatus().isWaiting() && d.getClaimedUntil() != null) && System.nanoTime() < until) {
            try {
                Thread.sleep(150);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            rows = readTx.execute(s -> deliveryRows.findByNotificationId(notificationId));
        }
        Map<Channel, TestChannelResult> byChannel = new EnumMap<>(Channel.class);
        byChannel.put(Channel.IN_APP, new TestChannelResult(Channel.IN_APP, TestStatus.SENT, null));
        for (Delivery d : rows == null ? List.<Delivery>of() : rows) {
            byChannel.put(d.getChannel(), result(d));
        }
        List<TestChannelResult> out = new ArrayList<>(byChannel.values());
        out.sort(Comparator.comparing(r -> r.channel().ordinal()));
        return out;
    }

    private static TestChannelResult result(Delivery d) {
        if (d.getStatus() == DeliveryStatus.SENT) {
            return new TestChannelResult(d.getChannel(), TestStatus.SENT, null);
        }
        // Skipped and Failed carry their reason; one still waiting (a retry is planned, or a worker still holds it) did not arrive yet
        DeliveryReason reason = d.getReason() != null ? d.getReason() : DeliveryReason.TIMEOUT;
        return new TestChannelResult(d.getChannel(), TestStatus.NOT_SENT, reason);
    }
}
