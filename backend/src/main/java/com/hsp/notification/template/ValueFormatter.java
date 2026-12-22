package com.hsp.notification.template;

import com.hsp.common.money.InrFormat;
import com.hsp.common.time.DateText;
import com.hsp.notification.api.Value;
import java.util.function.Function;

/**
 * Design 5.5: how a Value becomes text. Money as in the app ({@code ₹1,23,456.50}, AC-2.3), dates {@code 16-Dec-2026}, months
 * {@code Dec 2026}, labels from the bundle in the Recipient's language; text through the Safe message text rule.
 */
public final class ValueFormatter {

    private ValueFormatter() {}

    /** {@code label} gives the bundle text of a key in the Recipient's language (null when there is none). */
    public static SafeMessageText.Cleaned format(Value value, boolean allowLineBreaks, Function<String, String> label) {
        return switch (value) {
            case Value.Text t -> SafeMessageText.clean(t.text(), false);
            // a line of a multi-line Value is no cleaning where only one line fits (push, titles): it becomes a space without a warning
            case Value.MultiLineText t -> SafeMessageText.clean(
                    allowLineBreaks || t.text() == null ? t.text() : t.text().replaceAll("\r\n|\r|\n", " "), allowLineBreaks);
            case Value.Money m -> plain(InrFormat.format(m.amount()));
            case Value.Date d -> plain(DateText.date(d.date()));
            case Value.Month m -> plain(DateText.month(m.month()));
            case Value.Secret s -> SafeMessageText.clean(s.text(), false);
            case Value.Label l -> {
                String text = label.apply(l.key());
                if (text == null) {
                    throw new TemplateException("No text for the label " + l.key());
                }
                yield plain(text);
            }
            case Value.Omit o -> throw new IllegalArgumentException("An omitted Value has no text");
        };
    }

    private static SafeMessageText.Cleaned plain(String text) {
        return new SafeMessageText.Cleaned(text, false);
    }
}
