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
    SESSION_REUSED,
    /** A renewal token was used again inside the reuse window (two tabs, a lost answer, or a copied token). */
    SESSION_RENEWED_AGAIN,
    /** The official data of the society changed (F-003); the detail names the fields. */
    SOCIETY_PROFILE_CHANGED
}
