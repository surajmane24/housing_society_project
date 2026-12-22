package com.hsp.notification.api;

/** The way a Notification reaches a person (glossary "Channel"). {@code SMS} and {@code WHATSAPP} have no sender yet (D-19). */
public enum Channel {
    IN_APP,
    PUSH,
    EMAIL,
    SMS,
    WHATSAPP;

    /** Every Channel except the inbox has a Delivery. */
    public boolean isExternal() {
        return this != IN_APP;
    }
}
