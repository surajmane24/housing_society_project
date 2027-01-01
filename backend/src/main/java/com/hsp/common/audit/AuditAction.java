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
    /** B-089: the operator opened the number of the target for one network address; without the number and the address. */
    NUMBER_FREED,
    LOGOUT,
    LOGOUT_ALL,
    SESSION_REUSED,
    /** A renewal token was used again inside the reuse window (two tabs, a lost answer, or a copied token). */
    SESSION_RENEWED_AGAIN,
    /** The official data of the society changed (F-003); the detail names the fields. */
    SOCIETY_PROFILE_CHANGED,
    WING_CREATED,
    /** A wing's code or name changed; the detail has the field, from and to. */
    WING_CHANGED,
    WING_DELETED,
    FLAT_CREATED,
    /** A flat changed; the detail names the fields (and from and to for the area). */
    FLAT_CHANGED,
    FLAT_DELETED,
    /** A person was linked to a flat; the detail has the flat label, the memberId and the state (from null, to the link). */
    LINK_CREATED,
    LINK_ENDED,
    LINK_DATES_CORRECTED,
    LINK_REMOVED_BY_MISTAKE,
    LINK_PRIMARY_CHANGED,
    TENANCY_CHANGED,
    IMPORT,
    EXPORT,
    /** F-004: billing settings changed; the detail has fields, from and to. */
    BILLING_SETTINGS_CHANGED,
    CHARGE_HEAD_CREATED,
    CHARGE_HEAD_CHANGED,
    CHARGE_HEAD_ACTIVATED,
    CHARGE_HEAD_DEACTIVATED,
    CHARGE_HEAD_DELETED,
    CHARGE_RATE_ADDED,
    CHARGE_RATE_REMOVED,
    CHARGE_HEAD_FLAT_ADDED,
    CHARGE_HEAD_FLAT_REMOVED,
    CHARGE_HEAD_FLAT_UNITS_CHANGED,
    /** F-004: a bill run (manual or system), done or failed. */
    BILL_RUN,
    BILL_CANCELLED,
    /** F-005: a payment recorded (receipt number, flat label, amount, mode, received on; never the payer or a reference). */
    PAYMENT_RECORDED,
    PAYMENT_REVERSED,
    OPENING_BALANCE_CHANGED,
    OPENING_DATE_CHANGED,
    LATE_FEE_WAIVED,
    /** F-006: a one-time charge issued (title, category, method, rate, applies to, flats, total, due date; never a name or the description). */
    ONE_TIME_CHARGE_ISSUED,
    /** F-006: a whole one-time charge cancelled (reason, number of bills). */
    ONE_TIME_CHARGE_CANCELLED,
    /** F-010: a dues reminder sent by hand (target flat or dues list; detail flats, recipients, kind ONE or BULK; never a text). */
    DUES_REMINDER_SENT,
    /** F-010: society notification settings changed; detail field, from and to. */
    NOTIFICATION_SETTINGS_CHANGED,
    /** F-010: a person confirmed his e-mail address (target member; never the address or the code). */
    EMAIL_CONFIRMED,
    /** F-025 (AC-14.6): the first address of a person, or another one; detail {@code path} (SELF, ADMIN, OPERATOR), {@code oldHash}, {@code newHash}, {@code confirmed}. */
    EMAIL_SET,
    EMAIL_CHANGED,
    /** F-025: with {@code path} and {@code reason}. */
    EMAIL_CHANGE_REFUSED,
    /** F-025: a person started more changes of his address than allowed; once per window, as below. */
    EMAIL_CHANGE_LIMIT_REACHED,
    /** F-025: a Society Admin did more administration of people than allowed in an hour. */
    ADMIN_LIMIT_REACHED,
    /**
     * B-094: an invite, a new number or a new address was refused because of the data that is there already (target the Society Admin who tried; detail {@code kind}
     * INVITE, NUMBER or ADDRESS; never the number, the address, or whose it is).
     */
    ADMIN_ACTION_REFUSED,
    /** F-025 (AC-12.9): a resident's try to add a family member was refused; detail {@code reason}, never the number. */
    FAMILY_ADD_REFUSED,
    /** F-025: a resident reached the limit of added people or of refused tries. */
    FAMILY_ADD_LIMIT_REACHED,
    /** B-004: a person, or a society, asked for something heavy more often than allowed; detail {@code limit} and {@code most}, once per window. */
    REQUEST_LIMIT_REACHED,
    /** B-065: the virus check refused a PDF this person sent. Who and when; nothing about the file (AC-B065.4). */
    FILE_REFUSED_BY_SCAN,
    /** B-044: the operator wrote stored push tokens again with another key ({@code rekey-data}); how many and the number of the key. */
    DATA_KEY_CHANGED,
    /** F-007 (BR-13): an expense entered (category, amount, expense date, status, number of files; never vendor, texts or a reference). */
    EXPENSE_ENTERED,
    /** F-007: an expense changed (names of the changed fields; from and to of amount, date, category and status; files added and removed). */
    EXPENSE_CHANGED,
    EXPENSE_APPROVED,
    /** F-007: with the reason. */
    EXPENSE_REJECTED,
    /** F-007: with the reason. */
    EXPENSE_CANCELLED,
    /** F-007: "approval by a second person" switched; from and to. */
    EXPENSE_SETTINGS_CHANGED,
    /** F-008 (BR-18): a notice saved for the first time (category, number of files; never the title, the text or a file name, as below). */
    NOTICE_CREATED,
    NOTICE_DRAFT_DELETED,
    /** F-008: with urgent, number of files, number of readers. */
    NOTICE_PUBLISHED,
    /** F-008: the names of the changed fields, files added and removed. */
    NOTICE_CHANGED,
    NOTICE_PINNED,
    NOTICE_UNPINNED,
    /** F-008: with the reason. */
    NOTICE_WITHDRAWN,
    /** F-008: one file taken away (kind, position). */
    NOTICE_FILE_REMOVED,
    /** F-009 (BR-19): category, flat or common area, number of photos. No row of a complaint holds a title, a text, a name or a place. */
    COMPLAINT_RAISED,
    COMPLAINT_ASSIGNED,
    COMPLAINT_UNASSIGNED,
    /** F-009: "Work given to" changed; never its text. */
    COMPLAINT_WORK_GIVEN_CHANGED,
    COMPLAINT_STARTED,
    COMPLAINT_RESOLVED,
    /** F-009: by the raiser or by a handler. */
    COMPLAINT_REOPENED,
    /** F-009: the old and the new category. */
    COMPLAINT_CATEGORY_CHANGED,
    COMPLAINT_CONFIRMED,
    COMPLAINT_WITHDRAWN,
    COMPLAINT_AUTO_CLOSED,
    /** F-009: never the stars or the text. */
    COMPLAINT_RATED,
    /** F-009: the number of photos, as for a note. */
    COMPLAINT_COMMENT_ADDED,
    COMPLAINT_NOTE_ADDED,
    /** F-009: the kind and the reason. */
    COMPLAINT_TEXT_REMOVED,
    /** F-009: by the author or the committee, and the reason. */
    COMPLAINT_PHOTO_REMOVED,
    /** F-009: photos deleted 12 months after closing; how many. */
    COMPLAINT_PHOTOS_EXPIRED,
    /** F-012.1 (AC-11.6): bank account, period, counts. No row of a statement holds a bank text, a name, a UPI ID, a reference or the amount of a line. */
    STATEMENT_UPLOADED,
    STATEMENT_DELETED,
    /** F-012.1: one press of "Record": lines, payments and the total; each payment has its own row of F-005. */
    STATEMENT_RECORD_STARTED,
    /** F-012.1: the reason; never the note. */
    STATEMENT_LINE_SET_ASIDE,
    STATEMENT_LINE_BROUGHT_BACK,
    /** F-012.1: added, changed or deleted, and the names of the changed fields. */
    BANK_ACCOUNT_CHANGED,
    /** F-012.1: by a person; the id of the flat, never the payer. */
    REMEMBERED_PAYER_DELETED
}
