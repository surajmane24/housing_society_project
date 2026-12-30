package com.hsp.notification.service;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.security.CurrentUser;
import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.DeliveryStatus;
import com.hsp.notification.api.NotificationRequest;
import com.hsp.notification.api.NotificationService;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.config.F010NotificationTypes;
import com.hsp.notification.delivery.DeliveryWorker;
import com.hsp.notification.delivery.NotificationDispatcher;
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
 * {@link NotificationDispatcher} sends the Deliveries on its own thread (B-046). The answer comes at once; per Channel "Sent" or "Not
 * sent" with the reason (AC-12.2) is read afterwards by id. The Category "Account" is mandatory, so the person's switches and quiet
 * hours do not apply (AC-12.1).
 */
@Service
public class TestNotificationService {

    static final int LIMIT = 3;
    static final Duration WINDOW = Duration.ofHours(1);

    private final NotificationService notifications;
    private final NotificationRequestRepository requests;
    private final NotificationRepository notificationRows;
    private final DeliveryRepository deliveryRows;
    private final NotificationStore store;
    private final DeliveryWorker deliveries;
    private final NotificationDispatcher dispatcher;
    private final AdvisoryLock lock;
    private final TransactionTemplate tx;
    private final TransactionTemplate readTx;
    private final Clock clock;

    public TestNotificationService(NotificationService notifications, NotificationRequestRepository requests, NotificationRepository notificationRows,
            DeliveryRepository deliveryRows, NotificationStore store, DeliveryWorker deliveries, NotificationDispatcher dispatcher, AdvisoryLock lock,
            PlatformTransactionManager transactions, Clock clock) {
        this.notifications = notifications;
        this.requests = requests;
        this.notificationRows = notificationRows;
        this.deliveryRows = deliveryRows;
        this.store = store;
        this.deliveries = deliveries;
        this.dispatcher = dispatcher;
        this.lock = lock;
        this.tx = new TransactionTemplate(transactions);
        this.readTx = new TransactionTemplate(transactions);
        this.readTx.setReadOnly(true);
        this.clock = clock;
    }

    /** Stores the message and hands it to the dispatcher: the answer does not wait for a provider (AC-B046.2). */
    public TestNotificationResult send(CurrentUser caller) {
        String key = "test:" + UUID.randomUUID();
        String actor = AuditLog.currentActor();
        UUID id = tx.execute(s -> {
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
            notificationRows.findByRequestId(request).stream().findFirst().map(Notification::getId)
                    .ifPresent(n -> dispatcher.runAfterCommit(F010NotificationTypes.TEST_NOTIFICATION, () -> deliveries.sendNow(n, actor)));
            return request;
        });
        return readTx.execute(s -> new TestNotificationResult(id, results(id)));
    }

    /** What became of a test message of the caller in the last hour; every other id is not found. */
    public TestNotificationResult result(CurrentUser caller, UUID id) {
        return readTx.execute(s -> {
            requests.findById(id).filter(r -> r.getType().equals(F010NotificationTypes.TEST_NOTIFICATION) && caller.memberId().equals(r.getRequestedByMemberId())
                    && r.getCreatedAt().isAfter(clock.instant().minus(WINDOW))).orElseThrow(() -> new NotFoundException("Test message not found"));
            return new TestNotificationResult(id, results(id));
        });
    }

    private List<TestChannelResult> results(UUID request) {
        Notification notification = notificationRows.findByRequestId(request).stream().findFirst().orElse(null);
        if (notification == null) {
            return List.of(); // nobody to send to (the caller is not an active member any more)
        }
        Map<Channel, TestChannelResult> byChannel = new EnumMap<>(Channel.class);
        byChannel.put(Channel.IN_APP, new TestChannelResult(Channel.IN_APP, TestStatus.SENT, null));
        deliveryRows.findByNotificationId(notification.getId()).forEach(d -> byChannel.put(d.getChannel(), result(d)));
        return List.copyOf(byChannel.values()); // in the order of the enum
    }

    private static TestChannelResult result(Delivery d) {
        if (d.getStatus() == DeliveryStatus.SENT) {
            return new TestChannelResult(d.getChannel(), TestStatus.SENT, null);
        }
        if (d.getStatus().isWaiting() && (d.getClaimedUntil() != null || d.getAttemptCount() == 0)) {
            return new TestChannelResult(d.getChannel(), TestStatus.SENDING, null);
        }
        // Skipped and Failed carry their reason; one that waits after a try (a retry is planned) did not arrive in time
        DeliveryReason reason = d.getReason() != null ? d.getReason() : DeliveryReason.TIMEOUT;
        return new TestChannelResult(d.getChannel(), TestStatus.NOT_SENT, reason);
    }
}
