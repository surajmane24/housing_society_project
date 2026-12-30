package com.hsp.common.security;

import static com.hsp.common.security.Permission.BILLING_MANAGE;
import static com.hsp.common.security.Permission.BILLS_VIEW;
import static com.hsp.common.security.Permission.COMPLAINTS_MANAGE;
import static com.hsp.common.security.Permission.COMPLAINTS_OWN;
import static com.hsp.common.security.Permission.EXPENSES_APPROVE;
import static com.hsp.common.security.Permission.EXPENSES_MANAGE;
import static com.hsp.common.security.Permission.EXPENSES_VIEW;
import static com.hsp.common.security.Permission.EXPENSE_SETTINGS_MANAGE;
import static com.hsp.common.security.Permission.FLATS_EDIT;
import static com.hsp.common.security.Permission.FLATS_EXPORT;
import static com.hsp.common.security.Permission.FLATS_IMPORT;
import static com.hsp.common.security.Permission.FLATS_VIEW;
import static com.hsp.common.security.Permission.HOUSEHOLD_FAMILY;
import static com.hsp.common.security.Permission.DUES_REMIND;
import static com.hsp.common.security.Permission.DUES_VIEW;
import static com.hsp.common.security.Permission.NOTICES_MANAGE;
import static com.hsp.common.security.Permission.NOTICES_VIEW;
import static com.hsp.common.security.Permission.NOTICES_VIEW_WITHOUT_FLAT;
import static com.hsp.common.security.Permission.NOTICE_READS_VIEW;
import static com.hsp.common.security.Permission.NOTIFICATIONS_OWN;
import static com.hsp.common.security.Permission.NOTIFICATION_LOG_VIEW;
import static com.hsp.common.security.Permission.NOTIFICATION_LOG_VIEW_ALL;
import static com.hsp.common.security.Permission.NOTIFICATION_SETTINGS_MANAGE;
import static com.hsp.common.security.Permission.MY_BILLS;
import static com.hsp.common.security.Permission.MY_DUES;
import static com.hsp.common.security.Permission.PAYMENTS_MANAGE;
import static com.hsp.common.security.Permission.MY_FLAT;
import static com.hsp.common.security.Permission.PEOPLE_DEACTIVATE;
import static com.hsp.common.security.Permission.PEOPLE_EDIT;
import static com.hsp.common.security.Permission.PEOPLE_INVITE;
import static com.hsp.common.security.Permission.PEOPLE_LOGIN_EMAIL;
import static com.hsp.common.security.Permission.PEOPLE_VIEW;
import static com.hsp.common.security.Permission.PEOPLE_VIEW_MOBILE;
import static com.hsp.common.security.Permission.PROFILE_OWN;
import static com.hsp.common.security.Permission.RESIDENTS_MANAGE;
import static com.hsp.common.security.Permission.SESSION_OWN;
import static com.hsp.common.security.Permission.SOCIETY_EDIT;
import static com.hsp.common.security.Permission.SOCIETY_VIEW;
import static com.hsp.common.security.Permission.SOCIETY_VIEW_TAX;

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
        // F-010 (design 7.1): every role has its own inbox (NOTIFICATIONS_OWN), but not before the welcome step (no EVERYONE entry)
        // F-003 (design 7.1): every role sees the society profile. "My flat" comes with a resident role; a committee member with a
        // current link to a flat has a resident role too (ADR-009), so MY_FLAT reaches him through the union.
        TABLE.put(Role.SOCIETY_ADMIN, EnumSet.of(PEOPLE_VIEW, PEOPLE_VIEW_MOBILE, PEOPLE_INVITE, PEOPLE_EDIT, PEOPLE_DEACTIVATE, PEOPLE_LOGIN_EMAIL,
                SOCIETY_VIEW, SOCIETY_VIEW_TAX, SOCIETY_EDIT, FLATS_VIEW, FLATS_EDIT, RESIDENTS_MANAGE, FLATS_IMPORT, FLATS_EXPORT,
                BILLING_MANAGE, BILLS_VIEW, PAYMENTS_MANAGE, DUES_VIEW,
                NOTIFICATIONS_OWN, NOTIFICATION_SETTINGS_MANAGE, NOTIFICATION_LOG_VIEW, NOTIFICATION_LOG_VIEW_ALL, DUES_REMIND,
                EXPENSES_VIEW, EXPENSES_MANAGE, EXPENSES_APPROVE, EXPENSE_SETTINGS_MANAGE,
                NOTICES_VIEW, NOTICES_VIEW_WITHOUT_FLAT, NOTICES_MANAGE, NOTICE_READS_VIEW, COMPLAINTS_MANAGE));
        TABLE.put(Role.TREASURER, EnumSet.of(PEOPLE_VIEW, PEOPLE_VIEW_MOBILE, SOCIETY_VIEW, SOCIETY_VIEW_TAX, FLATS_VIEW, FLATS_EXPORT, BILLING_MANAGE, BILLS_VIEW, PAYMENTS_MANAGE, DUES_VIEW,
                NOTIFICATIONS_OWN, NOTIFICATION_SETTINGS_MANAGE, NOTIFICATION_LOG_VIEW, DUES_REMIND,
                EXPENSES_VIEW, EXPENSES_MANAGE, EXPENSES_APPROVE, NOTICES_VIEW, NOTICES_VIEW_WITHOUT_FLAT));
        TABLE.put(Role.COMMITTEE_MEMBER, EnumSet.of(PEOPLE_VIEW, SOCIETY_VIEW, FLATS_VIEW, NOTIFICATIONS_OWN,
                NOTICES_VIEW, NOTICES_VIEW_WITHOUT_FLAT, NOTICES_MANAGE, NOTICE_READS_VIEW, COMPLAINTS_MANAGE));
        TABLE.put(Role.OWNER, EnumSet.of(SOCIETY_VIEW, MY_FLAT, HOUSEHOLD_FAMILY, MY_BILLS, MY_DUES, NOTIFICATIONS_OWN, NOTICES_VIEW, COMPLAINTS_OWN));
        TABLE.put(Role.TENANT, EnumSet.of(SOCIETY_VIEW, MY_FLAT, HOUSEHOLD_FAMILY, MY_BILLS, MY_DUES, NOTIFICATIONS_OWN, NOTICES_VIEW, COMPLAINTS_OWN));
        TABLE.put(Role.FAMILY_MEMBER, EnumSet.of(SOCIETY_VIEW, MY_FLAT, NOTIFICATIONS_OWN, NOTICES_VIEW, COMPLAINTS_OWN));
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
