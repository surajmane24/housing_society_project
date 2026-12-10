package com.hsp.people.entity;

/** Stored status of a membership. "Invite expired" is calculated from {@code inviteExpiresAt}, not stored. */
public enum MemberStatus {
    INVITED,
    ACTIVE,
    DEACTIVATED
}
