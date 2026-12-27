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
    PEOPLE_DEACTIVATE,
    /** F-025: see the full e-mail address of a person of the society, where his login codes go, and how many people cannot log in for want of one. */
    PEOPLE_LOGIN_EMAIL,
    /** See the society profile (every member of the society). */
    SOCIETY_VIEW,
    /** See PAN and GSTIN of the society (Q12). */
    SOCIETY_VIEW_TAX,
    SOCIETY_EDIT,
    /** See wings, flats, households and the history of a flat. */
    FLATS_VIEW,
    /** Create, change and delete wings and flats. */
    FLATS_EDIT,
    /** Owners, tenants and family members of any flat, and the upgrade of F-002 people to flats (US-10). */
    RESIDENTS_MANAGE,
    FLATS_IMPORT,
    FLATS_EXPORT,
    /** See the own flat and its household (a resident with a current link). */
    MY_FLAT,
    /** Add and remove family members of the own household (Owner and Tenant, not Family member). */
    HOUSEHOLD_FAMILY,
    /** F-004: billing settings, charge heads, rates, selected flats, preview, generate and cancel bills. */
    BILLING_MANAGE,
    /** F-004: all bills and bill runs of the society. */
    BILLS_VIEW,
    /** F-004: the bills of the flats the person owns or rents. */
    MY_BILLS,
    /** F-005: record and reverse payments, opening balances. */
    PAYMENTS_MANAGE,
    /** F-005: payments, dues, flat accounts and receipts of the whole society. */
    DUES_VIEW,
    /** F-005: the dues, payments and receipts of the flats the person owns or rents. */
    MY_DUES,
    /** F-010: one's own inbox, notification settings, e-mail confirmation, test message and phones (every role). */
    NOTIFICATIONS_OWN,
    /** F-010: the society notification settings (automatic reminders, tenants, bill and payment notifications). */
    NOTIFICATION_SETTINGS_MANAGE,
    /** F-010: the notification log of the society, Categories "Bills & payments" and "Committee alerts". */
    NOTIFICATION_LOG_VIEW,
    /** F-010: the notification log of every Category. */
    NOTIFICATION_LOG_VIEW_ALL,
    /** F-010: send dues reminders to one flat or many flats. */
    DUES_REMIND,
    /** F-007: the expenses of the society, their bill files, the summary and the approval setting. */
    EXPENSES_VIEW,
    /** F-007: enter, change and cancel expenses, upload bill files. */
    EXPENSES_MANAGE,
    /** F-007: approve or reject an expense that somebody else sent (BR-4). */
    EXPENSES_APPROVE,
    /** F-007: switch the approval by a second person on or off. */
    EXPENSE_SETTINGS_MANAGE,
    /** F-008: the feed, a live notice and its files, for a person with a current flat link or {@link #NOTICES_VIEW_WITHOUT_FLAT}. */
    NOTICES_VIEW,
    /** F-008 (BR-4): reads notices also without a current flat link. */
    NOTICES_VIEW_WITHOUT_FLAT,
    /** F-008: write, publish, pin, change and withdraw notices, upload their files, see notices of every status. */
    NOTICES_MANAGE,
    /** F-008 (BR-15): who has read a notice, with names and counts. */
    NOTICE_READS_VIEW,
    /** F-009: raise complaints and follow the own ones, for a person with a current flat link; {@code ComplaintVisibility} asks for the link. */
    COMPLAINTS_OWN,
    /** F-009 (BR-3): every complaint of the society in the handler view, and every step of the committee. */
    COMPLAINTS_MANAGE
}
