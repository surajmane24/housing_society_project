package com.hsp.common.text;

/**
 * Which characters a name or a label may contain (O-S1, AC-1.10, BR-15). One rule for every name field of the product; the
 * same rule and the same test data exist in TypeScript ({@code safeText} in {@code packages/shared/validation/text.ts}, file
 * {@code test-fixtures/safe-text.json}).
 *
 * <p>Refused: Unicode categories Cc (control: NUL, tab, line break), Cf (format: zero-width space, right-to-left mark, byte
 * order mark), Zl, Zp (line and paragraph separator) and lone surrogates. One exception: the joiners ZWNJ (U+200C) and ZWJ
 * (U+200D) are allowed <b>between two Devanagari characters</b>, because half forms such as "क्‍ष" need them; at the start, at
 * the end or next to other text they have no use and only hide text.
 */
public final class TextRules {

    private static final int ZWNJ = 0x200C;
    private static final int ZWJ = 0x200D;

    private TextRules() {
    }

    /** True when the text has no refused character. Null and empty are safe (length is checked elsewhere). */
    public static boolean isSafe(CharSequence text) {
        return isSafe(text, false);
    }

    /** As {@link #isSafe(CharSequence)}; with {@code allowLineBreaks} U+000A and U+000D are allowed (D-20). */
    public static boolean isSafe(CharSequence text, boolean allowLineBreaks) {
        if (text == null) {
            return true;
        }
        int[] cps = text.toString().codePoints().toArray();
        for (int i = 0; i < cps.length; i++) {
            int cp = cps[i];
            if ((cp == ZWNJ || cp == ZWJ) && i > 0 && i + 1 < cps.length && isDevanagari(cps[i - 1]) && isDevanagari(cps[i + 1])) {
                continue;
            }
            if (allowLineBreaks && (cp == '\n' || cp == '\r')) {
                continue;
            }
            if (isRefused(cp)) {
                return false;
            }
        }
        return true;
    }

    /** True when the first character is a letter or a digit (BR-15: a name must not start with {@code =}, {@code @}, a space and so on). */
    public static boolean startsWithLetterOrDigit(CharSequence text) {
        if (text == null || text.length() == 0) {
            return false;
        }
        return Character.isLetterOrDigit(text.toString().codePointAt(0));
    }

    /**
     * The text without the spaces at both ends, <b>every</b> kind of space (B-057): the 25 code points with the Unicode property White_Space.
     * Use this and not {@code String.strip()} or {@code trim()}, which leave U+00A0, U+2007, U+202F or U+0085 and so let a "reason" of spaces
     * through. The TypeScript twin is {@code stripSpaces}; both read {@code test-fixtures/text-spaces.json}. Null stays null.
     */
    public static String strip(String text) {
        if (text == null) {
            return null;
        }
        int from = 0;
        int to = text.length();
        while (from < to && isSpace(text.charAt(from))) {
            from++;
        }
        while (to > from && isSpace(text.charAt(to - 1))) {
            to--;
        }
        return text.substring(from, to);
    }

    /** How many characters a person sees as typed: code points, as {@code char_length} of the database counts them (B-050). An emoji is one. */
    public static int length(String text) {
        return text.codePointCount(0, text.length());
    }

    /** Every line break as U+000A: CR LF and CR become LF. Before the length is counted. Null stays null. */
    public static String lines(String text) {
        return text == null ? null : text.replace("\r\n", "\n").replace('\r', '\n');
    }

    /** An explicit list, so that Java, the browsers and the engine of the phone app agree. All of them are one {@code char}. */
    static boolean isSpace(char c) {
        return c >= 0x0009 && c <= 0x000D || c == 0x0020 || c == 0x0085 || c == 0x00A0 || c == 0x1680 || c >= 0x2000 && c <= 0x200A
                || c == 0x2028 || c == 0x2029 || c == 0x202F || c == 0x205F || c == 0x3000;
    }

    /** Replaces every refused character by {@code ?}, for text of other people that goes into an audit row or a log. */
    public static String replaceUnsafe(String text) {
        if (text == null) {
            return null;
        }
        StringBuilder out = new StringBuilder();
        text.codePoints().forEach(cp -> out.appendCodePoint(isRefused(cp) ? '?' : cp));
        return out.toString();
    }

    /** The name of a file that somebody sent, for an answer, a row or an audit row: no path, no control characters, at most {@code max} characters. */
    public static String fileName(String name, int max) {
        String n = name == null ? "" : name.strip();
        int slash = Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\'));
        return cut(replaceUnsafe(slash >= 0 ? n.substring(slash + 1) : n), max);
    }

    /** At most {@code max} characters as the database counts them; half an emoji is never left. Null stays null. */
    public static String cut(String text, int max) {
        return text == null || length(text) <= max ? text : text.substring(0, text.offsetByCodePoints(0, max));
    }

    /** The text without its refused characters, and whether anything was removed (F-010 {@link #neutralise}). */
    public record Neutralised(String text, boolean changed) {}

    /**
     * F-010 (D-5, O-S2): the text with every refused character <b>removed</b> (not replaced): Cc, Cf, Zl, Zp and lone surrogates, except
     * ZWNJ and ZWJ between two Devanagari characters (the same rule as {@link #isSafe}). With {@code allowLineBreaks} U+000A and
     * U+000D stay. The result is always safe by {@link #isSafe(CharSequence, boolean)}. Null stays null.
     */
    public static Neutralised neutralise(String text, boolean allowLineBreaks) {
        if (text == null) {
            return new Neutralised(null, false);
        }
        int[] cps = text.codePoints().toArray();
        StringBuilder out = new StringBuilder(text.length());
        boolean changed = false;
        for (int i = 0; i < cps.length; i++) {
            int cp = cps[i];
            boolean keep;
            if ((cp == ZWNJ || cp == ZWJ) && i > 0 && i + 1 < cps.length && isDevanagari(cps[i - 1]) && isDevanagari(cps[i + 1])) {
                keep = true;
            } else if (allowLineBreaks && (cp == '\n' || cp == '\r')) {
                keep = true;
            } else {
                keep = !isRefused(cp);
            }
            if (keep) {
                out.appendCodePoint(cp);
            } else {
                changed = true;
            }
        }
        return new Neutralised(changed ? out.toString() : text, changed);
    }

    private static boolean isRefused(int cp) {
        int type = Character.getType(cp);
        return type == Character.CONTROL || type == Character.FORMAT || type == Character.LINE_SEPARATOR
                || type == Character.PARAGRAPH_SEPARATOR || type == Character.SURROGATE;
    }

    private static boolean isDevanagari(int cp) {
        return (cp >= 0x0900 && cp <= 0x097F) || (cp >= 0xA8E0 && cp <= 0xA8FF);
    }
}
