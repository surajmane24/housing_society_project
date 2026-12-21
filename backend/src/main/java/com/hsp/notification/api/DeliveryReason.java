package com.hsp.notification.api;

/** The fixed list of reasons of a Failed or Skipped Delivery and of a Delivery attempt (design 3.5); labels {@code deliveryReason.<CODE>}. */
public enum DeliveryReason {
    OFF_BY_YOU,
    NO_CONFIRMED_EMAIL,
    NO_DEVICE,
    NOT_SET_UP,
    ALREADY_READ,
    TOO_MANY,
    DAILY_EMAIL_LIMIT,
    PERSON_NOT_ACTIVE,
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
