package com.hsp.common.security;

/**
 * One name per allowed action. Endpoints check it with {@code @PreAuthorize("hasAuthority('PEOPLE_VIEW')")}.
 * A new feature adds its permissions here and one line per role in {@link RolePermissions}.
 */
public enum Permission {
    /** View and change one's own profile. */
    PROFILE_OWN,
    /** Log out of one's own sessions. */
    SESSION_OWN,
    PEOPLE_VIEW,
    PEOPLE_VIEW_MOBILE,
    PEOPLE_INVITE,
    PEOPLE_EDIT,
    PEOPLE_DEACTIVATE
}
