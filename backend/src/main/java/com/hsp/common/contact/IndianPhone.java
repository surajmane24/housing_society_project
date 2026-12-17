package com.hsp.common.contact;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A mobile or landline number of India in one stored form {@code +91XXXXXXXXXX} (F-003 design 3.1): spaces, {@code -},
 * {@code (} and {@code )} are removed; then an optional {@code +91}, {@code 91} (12 digits in all) or {@code 0} (11 digits in
 * all) is cut and ten digits {@code [1-9][0-9]{9}} must remain. Landlines with the area code in front are accepted
 * ({@code 022 2345 6789} becomes {@code +912223456789}). Not for login numbers: those are {@link MobileNumber}.
 */
public final class IndianPhone {

    private static final Pattern TEN_DIGITS = Pattern.compile("[1-9][0-9]{9}");

    private IndianPhone() {
    }

    /** The stored form, or empty when the text is not a number. */
    public static Optional<String> normalise(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String s = input.replace(" ", "").replace("-", "").replace("(", "").replace(")", "");
        if (s.startsWith("+91")) {
            s = s.substring(3);
        } else if (s.length() == 12 && s.startsWith("91")) {
            s = s.substring(2);
        } else if (s.length() == 11 && s.startsWith("0")) {
            s = s.substring(1);
        }
        return TEN_DIGITS.matcher(s).matches() ? Optional.of("+91" + s) : Optional.empty();
    }
}
