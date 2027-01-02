package com.hsp.billing.service;

/**
 * How two references of a payment are compared (F-012.1 design 16.9, A-14). Banks write the same reference with zeros or letters in front of it. What is stored stays as it was
 * written; the database makes the key beside it with {@code hsp_reference_key} (V45), and {@code ReferenceKeyIT} holds the two rules together.
 * <ul>
 * <li><b>The same:</b> equal without the zeros in front.
 * <li><b>Alike:</b> the same key, but not the same: {@code UTR633700000302} and {@code 633700000302}. That may be one payment or two of two banks, so it only ever asks.
 * </ul>
 */
public final class ReferenceKey {

    /** Fewer digits at the end stand behind the letters of many banks by chance. */
    private static final int ENOUGH_DIGITS = 8;

    private ReferenceKey() {}

    /** The run of digits at the end without zeros in front, when 8 or more are left; else the whole reference without zeros in front. @param reference capitals and digits, or null */
    public static String key(String reference) {
        if (reference == null) {
            return null;
        }
        int digits = reference.length();
        while (digits > 0 && reference.charAt(digits - 1) >= '0' && reference.charAt(digits - 1) <= '9') {
            digits--;
        }
        String atTheEnd = withoutZeros(reference.substring(digits));
        return atTheEnd.length() >= ENOUGH_DIGITS ? atTheEnd : plain(reference);
    }

    public static boolean same(String a, String b) {
        return a != null && b != null && plain(a).equals(plain(b));
    }

    /** A reference of zeros only stays what it is. */
    private static String plain(String reference) {
        String bare = withoutZeros(reference);
        return bare.isEmpty() ? reference : bare;
    }

    private static String withoutZeros(String s) {
        int i = 0;
        while (i < s.length() && s.charAt(i) == '0') {
            i++;
        }
        return s.substring(i);
    }
}
