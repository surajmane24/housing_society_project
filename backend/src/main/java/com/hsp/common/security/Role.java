package com.hsp.common.security;

/** The six roles of a society member (section 4a of the requirements). Super Admin and Security guard do not exist yet. */
public enum Role {
    SOCIETY_ADMIN(false),
    TREASURER(false),
    COMMITTEE_MEMBER(false),
    OWNER(true),
    TENANT(true),
    FAMILY_MEMBER(true);

    private final boolean resident;

    Role(boolean resident) {
        this.resident = resident;
    }

    /** Resident roles need a flat label (AC-5.2). */
    public boolean isResident() {
        return resident;
    }
}
