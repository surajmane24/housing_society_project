package com.hsp.notification.api;

/** The fixed list of reasons of a Failed or Skipped Delivery and of a Delivery attempt (design 3.5); labels {@code deliveryReason.<CODE>}. */
public enum DeliveryReason {
    OFF_BY_YOU,
    NO_CONFIRMED_EMAIL,
    NO_DEVICE,
    NOT_SET_UP,
    ALREADY_READ,
    TOO_MANY,
    /** The daily limit of the mail class is reached for the whole installation ({@link MailClass}). */
    DAILY_EMAIL_LIMIT,
    /** F-025 AC-2.6: the society has used its share of the daily limit of the mail class. */
    SOCIETY_EMAIL_LIMIT,
    /** B-091, B-113: its place is one of a later day, so the message waits for that day. Of an attempt only: its Delivery is still Queued. */
    HELD_FOR_NEXT_DAY,
    PERSON_NOT_ACTIVE,
    /**
     * SEC-7 (T-END): the Notification is of a relation-bound Category with a flat, and its person no longer holds a current link to
     * that flat with one of the stored audience relations (the same rule as the inbox, R-6a). The person may still be Active.
     */
    NO_LONGER_LINKED,
    /** F-008: the owning feature closed the Source while the Delivery waited, for example a withdrawn notice ({@link NotificationSourceGate}). */
    SOURCE_CLOSED,
    DEVICE_NOT_REGISTERED,
    ADDRESS_REFUSED,
    PROVIDER_ERROR,
    TIMEOUT,
    NO_CONNECTION,
    PROVIDER_BUSY,
    /** Not known whether sent: the server stopped during the provider call (R-1). Never retried. */
    INTERRUPTED,
    /** Log only: the type has no inbox (e-mail-only types). */
    NO_INBOX
}
