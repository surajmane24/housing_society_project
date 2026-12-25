package com.hsp.notification.delivery;

import com.hsp.notification.api.NotificationSourceGate;
import com.hsp.notification.api.NotificationSourceGate.Waiting;
import com.hsp.notification.store.NotificationStore.ClaimedDelivery;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Just before the send: is the Source of a Delivery closed for its person ({@link NotificationSourceGate})? One question per claimed batch and Source kind that
 * has a gate; no query for the others.
 */
@Component
public class SourceChecks {

    private static final Logger log = LoggerFactory.getLogger(SourceChecks.class);

    /** What the gate said about a Delivery. */
    public enum Answer {
        OPEN,
        CLOSED,
        /** The gate failed: not sent now, and not given up either. */
        UNKNOWN
    }

    private final Map<String, NotificationSourceGate> gates = new HashMap<>();
    private final TransactionTemplate readTx;

    public SourceChecks(ObjectProvider<NotificationSourceGate> gateBeans, PlatformTransactionManager transactions) {
        for (NotificationSourceGate g : (Iterable<NotificationSourceGate>) gateBeans.orderedStream()::iterator) {
            for (String kind : g.sourceKinds()) {
                if (gates.put(kind, g) != null) {
                    throw new IllegalStateException("Two Source gates for the Source kind " + kind);
                }
            }
        }
        this.readTx = new TransactionTemplate(transactions);
        this.readTx.setReadOnly(true);
    }

    /** The answers for one batch of claimed Deliveries (run with the society of the batch set). */
    public Round round(List<ClaimedDelivery> claimed) {
        Map<String, Set<Waiting>> asked = claimed.stream().filter(c -> c.sourceKind() != null && gates.containsKey(c.sourceKind()))
                .collect(Collectors.groupingBy(ClaimedDelivery::sourceKind, Collectors.mapping(SourceChecks::waiting, Collectors.toSet())));
        Map<String, Set<Waiting>> closed = new HashMap<>();
        Set<String> failed = new HashSet<>();
        asked.forEach((kind, waiting) -> {
            try {
                closed.put(kind, Objects.requireNonNull(readTx.execute(s -> gates.get(kind).closedFor(kind, waiting)), "the gate answered null"));
            } catch (RuntimeException e) {
                log.error("The Source gate of {} failed ({}); its Deliveries wait and are tried again", kind, e.getClass().getSimpleName());
                failed.add(kind);
            }
        });
        return new Round(closed, failed);
    }

    private static Waiting waiting(ClaimedDelivery c) {
        return new Waiting(c.sourceId(), c.memberId(), c.type(), c.requestKey());
    }

    /** One batch: the answers read for it. */
    public static final class Round {
        private final Map<String, Set<Waiting>> closed;
        private final Set<String> failed;

        Round(Map<String, Set<Waiting>> closed, Set<String> failed) {
            this.closed = closed;
            this.failed = failed;
        }

        public Answer of(ClaimedDelivery c) {
            if (c.sourceKind() == null) {
                return Answer.OPEN;
            }
            if (failed.contains(c.sourceKind())) {
                return Answer.UNKNOWN;
            }
            return closed.getOrDefault(c.sourceKind(), Set.of()).contains(waiting(c)) ? Answer.CLOSED : Answer.OPEN;
        }
    }
}
