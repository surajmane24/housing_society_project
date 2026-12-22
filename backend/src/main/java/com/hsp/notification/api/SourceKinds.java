package com.hsp.notification.api;

/** The Source kinds of F-004 and F-005 (design 0.2); a later feature adds its own constant in its own module. */
public final class SourceKinds {

    public static final String BILL = "BILL";
    public static final String PAYMENT = "PAYMENT";
    public static final String FLAT_DUES = "FLAT_DUES";
    public static final String BILL_RUN = "BILL_RUN";

    private SourceKinds() {}
}
