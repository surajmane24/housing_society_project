package com.hsp.notification.template;

import com.hsp.common.text.TextRules;
import java.util.regex.Pattern;

/**
 * Glossary "Safe message text" (O-S2, US-3, D-5): a Value is <b>neutralised, never refused</b> before it goes into a Template. Every
 * Cc, Cf, Zl, Zp character and lone surrogate is removed except ZWNJ/ZWJ between two Devanagari letters ({@link TextRules#neutralise},
 * AC-3.1). A line break stays only where allowed (multi-line Values in inbox and e-mail bodies) and becomes one space elsewhere (AC-3.2).
 * Tested against every case of {@code test-fixtures/safe-text.json} (AC-3.6).
 */
public final class SafeMessageText {

    private static final Pattern LINE_BREAK = Pattern.compile("\r\n|\r|\n");

    /** The clean text and whether it differs from the given one (for the warning of AC-3.5). */
    public record Cleaned(String text, boolean changed) {}

    private SafeMessageText() {}

    public static Cleaned clean(String value, boolean allowLineBreaks) {
        if (value == null) {
            return new Cleaned("", false);
        }
        String breaks = allowLineBreaks ? LINE_BREAK.matcher(value).replaceAll("\n") : LINE_BREAK.matcher(value).replaceAll(" ");
        boolean changed = !allowLineBreaks && !breaks.equals(value);
        TextRules.Neutralised n = TextRules.neutralise(breaks, allowLineBreaks);
        return new Cleaned(n.text(), changed || n.changed());
    }

    /** One header line: no line break, no control or format character (e-mail From name and subject, AC-3.4). */
    public static String oneLine(String value) {
        return clean(value, false).text();
    }
}
