package com.hsp.common.text;

import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.ValidationFailedException;
import java.util.List;

/**
 * The ONE rule for a reason a person has to write (B-055, B-057): what cannot be seen at both ends is removed, then 5 to 200 characters
 * remain, and the cleaned text is what is stored. Forms use {@link ReasonText}; a service that checks a reason together with other values
 * uses {@link #require}. The twin for web and phone is {@code reasonSchema} in {@code packages/shared/validation/reason.ts}; both are
 * proved by {@code test-fixtures/reason-rules.json}.
 *
 * <p>Characters are code points (D-32), as the database counts them. Inside the text nothing changes: the joiners between two Devanagari
 * characters stay, every other control or format character and a line break are refused ({@link TextRules#isSafe}).
 */
public final class ReasonRules {

    public static final int MIN = 5;
    public static final int MAX = 200;

    private ReasonRules() {}

    /** The text without every kind of space and the invisible characters of no width (zero width space, joiners, word joiner, byte order mark) at both ends. Null stays null. */
    public static String clean(String raw) {
        if (raw == null) {
            return null;
        }
        int from = 0;
        int to = raw.length();
        while (from < to && isNothing(raw.charAt(from))) {
            from++;
        }
        while (to > from && isNothing(raw.charAt(to - 1))) {
            to--;
        }
        return raw.substring(from, to);
    }

    /**
     * The cleaned reason.
     *
     * @throws ValidationFailedException on {@code field}: nothing left, a refused character, or not 5 to 200 characters
     */
    public static String require(String field, String raw) {
        String key = problem(raw, MIN, MAX);
        if (key != null) {
            throw new ValidationFailedException("1 field(s) are invalid",
                    List.of("validation.size".equals(key) ? FieldViolation.size(field, MIN, MAX) : new FieldViolation(field, key)));
        }
        return clean(raw);
    }

    /** What is wrong with the reason after it is cleaned, as a message key; null when it is fine. */
    static String problem(String raw, int min, int max) {
        String text = clean(raw);
        if (text == null || text.isEmpty()) {
            return "validation.required";
        }
        if (!TextRules.isSafe(text)) {
            return "validation.text";
        }
        int length = TextRules.length(text);
        return length < min || length > max ? "validation.size" : null;
    }

    private static boolean isNothing(char c) {
        return TextRules.isSpace(c) || c >= 0x200B && c <= 0x200D || c == 0x2060 || c == 0xFEFF;
    }
}
