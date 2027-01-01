package com.hsp.common.money;

import com.hsp.common.text.TextRules;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads an amount that somebody else wrote, exactly to the paisa (F-012.1 AC-3.2): {@code 1,23,456.00}, {@code 123,456.00}, {@code \u20b95,000}, {@code Rs. 5000.5},
 * {@code INR 5000}, with {@code Cr} or {@code Dr} behind it. More than 2 decimals, commas in other places, brackets, an exponent or any other character is not read;
 * nothing is rounded or guessed. For a file that HSP did not make; what a person types has the stricter rules of its form.
 */
public final class MoneyText {

    public enum Side { CREDIT, DEBIT }

    /**
     * @param amount with two decimals; negative when a minus stands before it, zero is possible
     * @param side null without {@code Cr} or {@code Dr}
     */
    public record Amount(BigDecimal amount, Side side) {
        /** Without the value, so that no amount of a file reaches a log. */
        @Override
        public String toString() {
            return "Amount[" + side + "]";
        }
    }

    private static final int LONGEST = 40;
    /** Plain, Indian grouping (2, 2, 3) or western grouping (3, 3). */
    private static final String DIGITS = "([0-9]{1,13}|[0-9]{1,2}(?:,[0-9]{2}){0,5},[0-9]{3}|[0-9]{1,3}(?:,[0-9]{3}){1,4})";
    private static final Pattern FORM = Pattern.compile("([+-]?) ?(?:(?:\u20b9|Rs\\.?|INR) ?)?([+-]?)" + DIGITS + "(\\.[0-9]{1,2})?(?: ?(Cr|Dr)\\.?)?", Pattern.CASE_INSENSITIVE);

    private MoneyText() {}

    /** Empty when the text is not exactly one amount; also for null and blank. */
    public static Optional<Amount> parse(String text) {
        String t = TextRules.strip(text);
        if (t == null || t.isEmpty() || t.length() > LONGEST) {
            return Optional.empty();
        }
        Matcher m = FORM.matcher(t);
        if (!m.matches() || !m.group(1).isEmpty() && !m.group(2).isEmpty()) {
            return Optional.empty();
        }
        BigDecimal amount = new BigDecimal(m.group(3).replace(",", "") + (m.group(4) == null ? "" : m.group(4))).setScale(2);
        boolean minus = "-".equals(m.group(1)) || "-".equals(m.group(2));
        Side side = m.group(5) == null ? null : m.group(5).equalsIgnoreCase("cr") ? Side.CREDIT : Side.DEBIT;
        return Optional.of(new Amount(minus ? amount.negate() : amount, side));
    }
}
