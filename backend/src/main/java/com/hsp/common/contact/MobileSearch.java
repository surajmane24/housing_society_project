package com.hsp.common.contact;

/**
 * The one rule for searching a mobile number in a list (SEC-26, BUG-4, E-17): used by the people list and, from F-003, by the
 * flat list, so every screen gives the same answer. The result is a SQL {@code LIKE} pattern, or an empty text when the
 * number must not be searched (the query then ignores it). Only digits go into a pattern, so nothing needs escaping.
 *
 * <p>Without the right to see full numbers the search accepts only the last 4 digits or fewer: a search by a complete
 * number would confirm a guess of the six digits that are hidden (SEC-26).
 */
public final class MobileSearch {

    /** The longest search a caller without the right may make: the digits the list shows. */
    public static final int MAX_DIGITS_WITHOUT_RIGHT = 4;

    private MobileSearch() {
    }

    /** The {@code LIKE} pattern for {@code text}, or "" when the number is not searched. */
    public static String pattern(String text, boolean mayViewMobile) {
        String digits = digitsOf(text);
        if (digits.isEmpty()) {
            return "";
        }
        if (!mayViewMobile) {
            return digits.length() <= MAX_DIGITS_WITHOUT_RIGHT ? "%" + digits : "";
        }
        return "%" + digits + "%";
    }

    /** The digits of {@code text} after removing spaces, {@code -} and {@code +}; "" when anything else is in it. */
    static String digitsOf(String text) {
        if (text == null) {
            return "";
        }
        String digits = text.replace(" ", "").replace("-", "").replace("+", "");
        return digits.chars().allMatch(c -> c >= '0' && c <= '9') ? digits : "";
    }
}
