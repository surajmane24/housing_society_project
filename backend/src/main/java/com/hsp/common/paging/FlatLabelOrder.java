package com.hsp.common.paging;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * B-043: the one natural order of flat labels, {@code A-2} before {@code A-10}, for every list. A list that the database sorts uses the
 * generated columns of V42 through {@link #STORED} or {@link #OF_A_FLAT} (with {@link PageQuery#toPageableByPaths}); a list that is put
 * together in Java uses {@link #NATURAL}, the same rule. Two labels with the same key ({@code A-1}, {@code A-01}) come in the order of their
 * text, so none is lost or shown twice between two pages.
 */
public final class FlatLabelOrder {

    /** The paths behind the sort name {@code flatLabel} of a row that keeps the label of its flat (a bill, a payment). */
    public static final List<String> STORED = List.of("flatLabelSort", "flatLabel");

    /** The paths behind the sort name {@code label} of a flat itself: its wing, then its number. */
    public static final List<String> OF_A_FLAT = List.of("wing.codeSort", "numberSort", "wing.code", "number");

    /** For {@link PageQuery#toPageableByPaths}: a list whose rows keep the label; every other sort name is the path itself. */
    public static final Map<String, List<String>> STORED_PATHS = Map.of("flatLabel", STORED);

    /** The order of {@link #STORED}, for lists that are sorted in Java. Never "equal" for two different labels. */
    public static final Comparator<String> NATURAL = Comparator.comparing(FlatLabelOrder::key).thenComparing(Comparator.naturalOrder());

    private static final int WIDTH = 30;

    private FlatLabelOrder() {}

    /** What the function {@code hsp_natural_key} of the database gives: small letters a to z, every run of digits filled up to 30. */
    public static String key(String label) {
        StringBuilder out = new StringBuilder(label.length() + WIDTH);
        for (int i = 0; i < label.length(); i++) {
            char c = label.charAt(i);
            if (c < '0' || c > '9') {
                out.append(c >= 'A' && c <= 'Z' ? (char) (c + 32) : c);
                continue;
            }
            int end = i;
            while (end < label.length() && label.charAt(end) >= '0' && label.charAt(end) <= '9') {
                end++;
            }
            while (i < end - 1 && label.charAt(i) == '0') {
                i++; // the zeros in front say nothing
            }
            out.repeat("0", Math.max(0, WIDTH - (end - i))).append(label, i, end);
            i = end - 1;
        }
        return out.toString();
    }
}
