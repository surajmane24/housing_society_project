package com.hsp.notification.api;

/** Glossary "Delivery status" (AC-8.1). {@code FAILED} and {@code SKIPPED} always carry a {@link DeliveryReason}. */
public enum DeliveryStatus {
    QUEUED,
    HELD,
    SENT,
    FAILED,
    SKIPPED;

    public boolean isWaiting() {
        return this == QUEUED || this == HELD;
    }
}
