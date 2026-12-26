package com.hsp.complaint.entity;

/**
 * Everything that can happen to a complaint. The audience belongs to the kind and is never chosen by a caller; the database checks the same pairs
 * ({@code ck_complaint_entry_audience}).
 */
public enum EntryKind {
    RAISED(EntryAudience.ALL),
    ASSIGNED(EntryAudience.HANDLERS),
    UNASSIGNED(EntryAudience.HANDLERS),
    WORK_GIVEN_CHANGED(EntryAudience.HANDLERS),
    STARTED(EntryAudience.ALL),
    RESOLVED(EntryAudience.ALL),
    REOPENED_BY_RAISER(EntryAudience.ALL),
    REOPENED_BY_HANDLER(EntryAudience.ALL),
    CATEGORY_CHANGED(EntryAudience.HANDLERS),
    CONFIRMED(EntryAudience.ALL),
    WITHDRAWN(EntryAudience.ALL),
    AUTO_CLOSED(EntryAudience.ALL),
    RATED(EntryAudience.ALL),
    COMMENT(EntryAudience.ALL),
    NOTE(EntryAudience.HANDLERS),
    TEXT_REMOVED(EntryAudience.HANDLERS),
    PHOTO_REMOVED(EntryAudience.HANDLERS),
    PHOTOS_EXPIRED(EntryAudience.HANDLERS);

    private final EntryAudience audience;

    EntryKind(EntryAudience audience) {
        this.audience = audience;
    }

    public EntryAudience audience() {
        return audience;
    }
}
