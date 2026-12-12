package com.hsp.common.security;

import static com.hsp.common.security.Permission.PEOPLE_DEACTIVATE;
import static com.hsp.common.security.Permission.PEOPLE_EDIT;
import static com.hsp.common.security.Permission.PEOPLE_INVITE;
import static com.hsp.common.security.Permission.PEOPLE_VIEW;
import static com.hsp.common.security.Permission.PEOPLE_VIEW_MOBILE;
import static com.hsp.common.security.Permission.PROFILE_OWN;
import static com.hsp.common.security.Permission.SESSION_OWN;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The permission table of section 4a, in one place (AC-3.3, AC-3.1). A person with several roles has the union.
 * Nothing else in the code decides what a role may do.
 */
public final class RolePermissions {

    private static final Set<Permission> EVERYONE = EnumSet.of(PROFILE_OWN, SESSION_OWN);
    private static final Map<Role, Set<Permission>> TABLE = new EnumMap<>(Role.class);

    static {
        TABLE.put(Role.SOCIETY_ADMIN, EnumSet.of(PEOPLE_VIEW, PEOPLE_VIEW_MOBILE, PEOPLE_INVITE, PEOPLE_EDIT, PEOPLE_DEACTIVATE));
        TABLE.put(Role.TREASURER, EnumSet.of(PEOPLE_VIEW, PEOPLE_VIEW_MOBILE));
        TABLE.put(Role.COMMITTEE_MEMBER, EnumSet.of(PEOPLE_VIEW));
        TABLE.put(Role.OWNER, EnumSet.noneOf(Permission.class));
        TABLE.put(Role.TENANT, EnumSet.noneOf(Permission.class));
        TABLE.put(Role.FAMILY_MEMBER, EnumSet.noneOf(Permission.class));
    }

    private RolePermissions() {}

    /** The permissions of one role, including the ones every role has. */
    public static Set<Permission> of(Role role) {
        EnumSet<Permission> all = EnumSet.copyOf(EVERYONE);
        all.addAll(TABLE.get(role));
        return all;
    }

    /** The union over all roles. No role at all gives no permission. */
    public static Set<Permission> of(Set<Role> roles) {
        EnumSet<Permission> all = EnumSet.noneOf(Permission.class);
        roles.forEach(r -> all.addAll(of(r)));
        return all;
    }

    /** What a person sees before the welcome step of the first login (AC-5.6): profile and logout only. */
    public static Set<Permission> beforeWelcome() {
        return EnumSet.copyOf(EVERYONE);
    }
}
