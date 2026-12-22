package com.hsp.notification.entity;

/** State of a Notification request (outbox row): waiting for expansion, expanded, or given up (failure code). */
public enum RequestStatus {
    PENDING,
    DONE,
    FAILED
}
