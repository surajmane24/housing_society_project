package com.hsp.notification.api;

/**
 * A society notification setting a type obeys (design 5.2 step 2): {@code TENANTS} removes Tenant-only Recipients when
 * "tenants included" is Off; {@code RESIDENT_BILL_PAYMENT} removes every Recipient when bill and payment notifications to
 * residents are Off.
 */
public enum SocietySwitch {
    TENANTS,
    RESIDENT_BILL_PAYMENT
}
