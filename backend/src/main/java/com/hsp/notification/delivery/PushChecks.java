package com.hsp.notification.delivery;

import com.hsp.notification.api.Channel;
import com.hsp.notification.api.DeliveryReason;
import com.hsp.notification.api.Priority;
import com.hsp.notification.store.NotificationStore;
import com.hsp.notification.store.NotificationStore.ClaimedDelivery;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Design 5.4 step 2, the push part (T-C4): just before the send, a HELD push whose Inbox item was read meanwhile is Skipped
 * "Already read" (AC-10.3), and a Normal push to a person who already got {@code maxPerHour} (10) Normal pushes in the last 60 minutes is
 * Skipped "Too many" (AC-10.4; Urgent pushes are not counted and not limited, AC-10.2). Two queries per round of claimed Deliveries; the
 * pushes let through in the same round count too, so one round never passes the limit. Soft across two servers (design 5.9).
 */
@Component
public class PushChecks {

    static final Duration WINDOW = Duration.ofHours(1);

    private final NotificationStore store;
    private final TransactionTemplate readTx;
    private final int maxPerHour;

    public PushChecks(NotificationStore store, PlatformTransactionManager transactions, PushProperties properties) {
        this.store = store;
        this.readTx = new TransactionTemplate(transactions);
        this.readTx.setReadOnly(true);
        this.maxPerHour = properties.maxPerHour();
    }

    /** The facts for one round of claimed Deliveries (no query when there is no push among them). */
    public Round round(List<ClaimedDelivery> claimed, Instant now) {
        List<ClaimedDelivery> pushes = claimed.stream().filter(c -> c.channel() == Channel.PUSH).toList();
        if (pushes.isEmpty()) {
            return new Round(Set.of(), new HashMap<>(), maxPerHour);
        }
        Round r = readTx.execute(s -> new Round(store.heldPushesAlreadyRead(pushes.stream().map(ClaimedDelivery::id).toList()),
                store.normalPushesSentSince(pushes.stream().map(ClaimedDelivery::memberId).distinct().toList(), now.minus(WINDOW)), maxPerHour));
        return r == null ? new Round(Set.of(), new HashMap<>(), maxPerHour) : r;
    }

    /** One round: answers in the order the worker asks; a push that is let through counts for the next one of the same person. */
    public static final class Round {
        private final Set<UUID> alreadyRead;
        private final Map<UUID, Integer> sent;
        private final int max;

        Round(Set<UUID> alreadyRead, Map<UUID, Integer> sent, int max) {
            this.alreadyRead = alreadyRead;
            this.sent = sent;
            this.max = max;
        }

        /** The reason to skip this Delivery now, or empty to send it. */
        public Optional<DeliveryReason> skip(ClaimedDelivery c) {
            if (c.channel() != Channel.PUSH) {
                return Optional.empty();
            }
            if (alreadyRead.contains(c.id())) {
                return Optional.of(DeliveryReason.ALREADY_READ);
            }
            if (c.priority() == Priority.NORMAL) {
                int n = sent.getOrDefault(c.memberId(), 0);
                if (n >= max) {
                    return Optional.of(DeliveryReason.TOO_MANY);
                }
                sent.put(c.memberId(), n + 1);
            }
            return Optional.empty();
        }
    }
}
