package com.hsp.notification.entity;

/** Result of a Delivery attempt; {@code null} on the row while the attempt is running (claimed, provider not answered yet). */
public enum AttemptResult {
    ACCEPTED,
    TEMPORARY_FAILURE,
    PERMANENT_FAILURE,
    NOT_SENT,
    INTERRUPTED
}
