package com.hsp.common.audit;

/** The recorded events (BR-13). A new feature adds its own here. */
public enum AuditAction {
    SETUP,
    INVITE,
    INVITE_RENEWED,
    INVITE_CANCELLED,
    ACTIVATED,
    ROLES_CHANGED,
    PERSON_CHANGED,
    DEACTIVATED,
    REACTIVATED,
    MOBILE_CHANGED,
    LOGIN,
    LOGIN_FAILED,
    LOGOUT,
    LOGOUT_ALL,
    SESSION_REUSED
}
