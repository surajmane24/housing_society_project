package com.hsp.notification.api;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * SPI (ADR-016 amendment 2026-12-24, F-008 AC-12.8): the owning feature says which of its Sources are closed now (a withdrawn or expired notice), so
 * that a push or e-mail about them that still waits (queued, held in quiet hours, waiting for a retry) is not sent any more: the Delivery is Skipped
 * {@link DeliveryReason#SOURCE_CLOSED}. Asked once per claimed batch and kind, just before the send, in a read transaction bound to the society.
 * A Source kind without a gate bean is never asked and its Deliveries go out as always. The Inbox item stays; what "Open" does is up to
 * {@link NotificationSourceAccess}.
 *
 * <p>A Source that is private to some people answers per person (ADR-016 amendment 2026-12-25, F-009 AC-14.9): it overrides {@link #closedFor}, which gets
 * every waiting Delivery of the batch with its person. The other gates only answer {@link #closed}.
 *
 * <p>When a gate throws, nothing about its kind is sent in that round: these Deliveries wait and are tried again like after a temporary failure of the
 * provider (1, 5 and 30 minutes, then Failed). Deliveries of other kinds are not touched by it.
 */
public interface NotificationSourceGate {

    /** The Source kinds this bean answers for; one bean per kind. */
    Set<String> sourceKinds();

    /** Those of these Sources about which nothing may be sent any more, unknown ones too; never null. */
    Set<UUID> closed(String sourceKind, Collection<UUID> sourceIds);

    /**
     * One Delivery that is about to be sent.
     *
     * @param memberId   the person it goes to
     * @param type       the Notification type
     * @param requestKey the key of the request it comes from, as the feature chose it
     */
    record Waiting(UUID sourceId, UUID memberId, String type, String requestKey) {}

    /** Those of these Deliveries that may not be sent any more; never null. As the default: all about a closed Source. */
    default Set<Waiting> closedFor(String sourceKind, Collection<Waiting> waiting) {
        Set<UUID> closed = closed(sourceKind, waiting.stream().map(Waiting::sourceId).collect(Collectors.toSet()));
        return waiting.stream().filter(w -> closed.contains(w.sourceId())).collect(Collectors.toSet());
    }
}
