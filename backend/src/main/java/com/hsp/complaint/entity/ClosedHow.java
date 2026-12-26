package com.hsp.complaint.entity;

/** How a closed complaint was closed. */
public enum ClosedHow {
    /** By the resident. */
    CONFIRMED,
    /** By HSP, 7 times 24 hours after "Resolved". */
    AUTO,
    /** By the resident, before it was resolved. */
    WITHDRAWN
}
