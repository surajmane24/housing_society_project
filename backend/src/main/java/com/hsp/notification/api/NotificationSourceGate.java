package com.hsp.notification.api;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * SPI (ADR-016 amendment 2026-12-24, F-008 AC-12.8): the owning feature says which of its Sources are closed now (a withdrawn or expired notice), so
 * that a push or e-mail about them that still waits (queued, held in quiet hours, waiting for a retry) is not sent any more: the Delivery is Skipped
 * {@link DeliveryReason#SOURCE_CLOSED}. Asked once per claimed batch and kind, just before the send, in a read transaction bound to the society.
 * A Source kind without a gate bean is never asked and its Deliveries go out as always. The Inbox item stays; what "Open" does is up to
 * {@link NotificationSourceAccess}.
 *
 * <p>When a gate throws, nothing about its kind is sent in that round: these Deliveries wait and are tried again like after a temporary failure of the
 * provider (1, 5 and 30 minutes, then Failed). Deliveries of other kinds are not touched by it.
 */
public interface NotificationSourceGate {

    /** The Source kinds this bean answers for; one bean per kind. */
    Set<String> sourceKinds();

    /** Those of these Sources about which nothing may be sent any more, unknown ones too; never null. */
    Set<UUID> closed(String sourceKind, Collection<UUID> sourceIds);
}
