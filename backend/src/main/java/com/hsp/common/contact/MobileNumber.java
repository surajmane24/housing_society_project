package com.hsp.common.contact;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * An Indian mobile number in one format (AC-1.3, BR-4). Stored and sent as {@code +919876543210}, shown as
 * {@code +91 ******3210}. {@link #toString()} is masked on purpose, so a number that ends up in a log line or an
 * exception text is never complete (AC-8.4). The same rules and the same test data exist in TypeScript
 * ({@code normalizeMobile} in {@code packages/shared/validation}, file {@code test-fixtures/mobile-numbers.json}).
 */
public final class MobileNumber {

    private static final Pattern NATIONAL = Pattern.compile("[6-9][0-9]{9}");
    private static final Pattern ALL_DIGITS = Pattern.compile("[0-9]+");

    private final String national;

    private MobileNumber(String national) {
        this.national = national;
    }

    /** Accepts {@code 9876543210}, {@code +91 98765 43210}, {@code 09876543210}, {@code 91-98765-43210}. */
    public static Optional<MobileNumber> parse(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String s = input.replace(" ", "").replace("-", "");
        if (s.startsWith("+91")) {
            s = s.substring(3);
        } else if (s.length() == 12 && s.startsWith("91")) {
            s = s.substring(2);
        } else if (s.length() == 11 && s.startsWith("0")) {
            s = s.substring(1);
        }
        if (!ALL_DIGITS.matcher(s).matches() || !NATIONAL.matcher(s).matches()) {
            return Optional.empty();
        }
        return Optional.of(new MobileNumber(s));
    }

    public static MobileNumber of(String input) {
        return parse(input).orElseThrow(() -> new IllegalArgumentException("Not a valid mobile number"));
    }

    /** {@code +919876543210}. Keep it out of logs; use it for storage and sending only. */
    public String e164() {
        return "+91" + national;
    }

    /** {@code +91 ******3210}. */
    public String masked() {
        return maskedOf(e164());
    }

    /** Masks a stored {@code +91...} number (the last 4 digits stay). */
    public static String maskedOf(String e164) {
        if (e164 == null || e164.length() < 4) {
            return "******";
        }
        return "+91 ******" + e164.substring(e164.length() - 4);
    }

    /** The last four digits, for the partial search of people who may not see full numbers. */
    public String lastFour() {
        return national.substring(6);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof MobileNumber other && other.national.equals(national);
    }

    @Override
    public int hashCode() {
        return national.hashCode();
    }

    @Override
    public String toString() {
        return masked();
    }
}
