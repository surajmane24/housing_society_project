package com.hsp.notification.api;

/** The Category codes of F-010 itself (design 0.2). {@code BILLS_PAYMENTS} belongs to billing; later features add theirs. */
public final class Categories {

    /** "Account": mandatory, shown to everyone, locked in the settings (BR-10). */
    public static final String ACCOUNT = "ACCOUNT";
    /** "Committee alerts": Society Admin and Treasurer (section 4a). */
    public static final String COMMITTEE_ALERTS = "COMMITTEE_ALERTS";

    private Categories() {}
}
