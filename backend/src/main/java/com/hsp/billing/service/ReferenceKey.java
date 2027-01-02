package com.hsp.billing.service;

/** Stub for T-22: references are compared as they are written. */
public final class ReferenceKey {

    private ReferenceKey() {}

    public static String key(String reference) {
        return reference;
    }

    public static boolean same(String a, String b) {
        return a.equals(b);
    }
}
