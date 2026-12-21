package com.hsp.notification.api;

import java.util.List;

/**
 * The one entry point for every feature (BR-1, D-1). Every method must run inside the caller's transaction (a call outside one is
 * a programming error). {@code request} writes one outbox row and nothing else; the Notifications are made after the commit by
 * the worker (AC-1.1, AC-1.2). Same type and request key again = no new row (AC-1.3).
 */
public interface NotificationService {

    /** One request; true when it was new, false when the same type and key already existed. */
    boolean request(NotificationRequest request);

    /** Many requests in one batch (a bill run); the number that were new. */
    int requestAll(List<NotificationRequest> requests);

    /**
     * Writes the request and expands it in the caller's transaction (design 5.2 step 3): the Recipients are known when the call
     * returns (dues reminder, test message, e-mail code). Deliveries are still sent after the commit.
     */
    List<Recipient> requestNow(NotificationRequest request);

    /**
     * The newest request of one of these types for a flat that reached at least one person (a reminder that was sent), for the line
     * "Last reminder" on the flat account (AC-13.6). Empty when there is none. No names, no texts.
     */
    java.util.Optional<LastRequest> lastRequest(java.util.UUID flatId, java.util.Collection<String> types);

    /** When a request was made and how many people it reached. */
    record LastRequest(java.time.Instant at, int recipients) {}
}
