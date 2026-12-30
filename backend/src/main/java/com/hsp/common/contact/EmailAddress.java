package com.hsp.common.contact;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * One e-mail address (F-025 AC-6.7, 11.5): at most 254 characters, the usual format, ASCII only (N-1), so no hidden character, no space, no
 * list or group syntax and nothing that could break a mail header. Plain spaces around it are removed. It is stored as typed
 * ({@link #value()}) and compared without regard to upper and lower case ({@link #normalised()}); nothing else is treated as equal.
 * {@link #toString()} is masked on purpose (AC-14.4), as in {@link MobileNumber}. The same rules and the same test data exist in TypeScript
 * ({@code packages/shared/validation/email.ts}, file {@code test-fixtures/email-addresses.json}).
 */
public final class EmailAddress {

    public static final int MAX_LENGTH = 254;

    private static final String ATOM = "[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+";
    private static final String LABEL = "[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?";
    /** The part before the @ (dot-atom, at most 64), then at least two labels; the last one starts with a letter, so it is no IP address. */
    private static final Pattern FORMAT = Pattern.compile("(?=[^@]{1,64}@)" + ATOM + "(?:\\." + ATOM + ")*@(?:" + LABEL
            + "\\.)+[A-Za-z][A-Za-z0-9-]{0,61}[A-Za-z0-9]");

    /**
     * The format rule for {@code regexp_like} in a query, so that counting in the database and {@link #parse} never disagree (B-098). To be used on the trimmed
     * text together with {@link #MAX_LENGTH}.
     */
    public static final String SQL_FORMAT = "^(?:" + FORMAT.pattern() + ")$";

    private final String value;

    private EmailAddress(String value) {
        this.value = value;
    }

    /** The address, or empty when the text is not one (null and blank included). */
    public static Optional<EmailAddress> parse(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String s = withoutSpacesAround(input);
        return s.length() <= MAX_LENGTH && FORMAT.matcher(s).matches() ? Optional.of(new EmailAddress(s)) : Optional.empty();
    }

    public static EmailAddress of(String input) {
        return parse(input).orElseThrow(() -> new IllegalArgumentException("Not a valid e-mail address"));
    }

    /** As typed. For storage and sending only; never for a log line. */
    public String value() {
        return value;
    }

    /** The form for comparing: lower case. */
    public String normalised() {
        return normalise(value);
    }

    /** What the keyed hash of an address is made from, everywhere (design 7.4): the domain {@code email:} and the normalised address. */
    public String hashKey() {
        return hashKey(value);
    }

    public String masked() {
        return mask(value);
    }

    /** The comparing form of a stored text, also of one from before F-025 that breaks the format rule. Null stays null. */
    public static String normalise(String stored) {
        return stored == null ? null : stored.strip().toLowerCase(Locale.ROOT);
    }

    /** {@link #hashKey()} of a stored text. */
    public static String hashKey(String stored) {
        return "email:" + normalise(stored);
    }

    /** {@code a***@example.in}: the first character and the domain (AC-14.4). */
    public static String mask(String stored) {
        int at = stored == null ? -1 : stored.lastIndexOf('@');
        if (at < 1) {
            return "***";
        }
        return stored.substring(0, stored.offsetByCodePoints(0, 1)) + "***" + stored.substring(at);
    }

    private static String withoutSpacesAround(String text) {
        int from = 0;
        int to = text.length();
        while (from < to && text.charAt(from) == ' ') {
            from++;
        }
        while (to > from && text.charAt(to - 1) == ' ') {
            to--;
        }
        return text.substring(from, to);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof EmailAddress other && other.normalised().equals(normalised());
    }

    @Override
    public int hashCode() {
        return normalised().hashCode();
    }

    @Override
    public String toString() {
        return masked();
    }
}
