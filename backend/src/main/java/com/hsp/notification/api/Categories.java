package com.hsp.notification.api;

/**
 * The Category codes of Phase 1 (design 0.2). {@code BILLS_PAYMENTS} is contributed as a bean by billing (relation-bound, R-6a); its code
 * lives here because the log filter of the Treasurer (AC-13.2) names it. Later features add theirs in their own module.
 */
public final class Categories {

    /** "Account": mandatory, shown to everyone, locked in the settings (BR-10). */
    public static final String ACCOUNT = "ACCOUNT";
    /** "Committee alerts": Society Admin and Treasurer (section 4a). */
    public static final String COMMITTEE_ALERTS = "COMMITTEE_ALERTS";
    /** "Bills & payments": bean in {@code com.hsp.billing.service.BillingNotificationTypes}. */
    public static final String BILLS_PAYMENTS = "BILLS_PAYMENTS";

    private Categories() {}
}
