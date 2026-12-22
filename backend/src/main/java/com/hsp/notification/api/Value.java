package com.hsp.notification.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Objects;

/**
 * Glossary "Value": what a feature gives for a Placeholder (design 0.2). Money and dates stay typed until the Template formats
 * them (C-13). Text is cleaned by the Safe message text rule at render time (D-5). {@code secret} is never stored (trap 8) and
 * only types with {@code transientValues} accept it; {@code omit} leaves the line of its Placeholder out.
 */
public sealed interface Value {

    record Text(String text) implements Value {
        public Text {
            Objects.requireNonNull(text, "text");
        }
    }

    /** Text that may keep line breaks, in inbox and e-mail bodies only (AC-3.2). */
    record MultiLineText(String text) implements Value {
        public MultiLineText {
            Objects.requireNonNull(text, "text");
        }
    }

    record Money(BigDecimal amount) implements Value {
        public Money {
            Objects.requireNonNull(amount, "amount");
        }
    }

    record Date(LocalDate date) implements Value {
        public Date {
            Objects.requireNonNull(date, "date");
        }
    }

    record Month(YearMonth month) implements Value {
        public Month {
            Objects.requireNonNull(month, "month");
        }
    }

    /** A text of the Template bundle, in the Recipient's language (for example the kind of a reversal). */
    record Label(String key) implements Value {
        public Label {
            if (key == null || !key.matches("^[A-Za-z0-9_.]{1,120}$")) {
                throw new IllegalArgumentException("Label key must be a bundle key: " + key);
            }
        }
    }

    /** Never stored and never logged (e-mail code). */
    record Secret(String text) implements Value {
        public Secret {
            Objects.requireNonNull(text, "text");
        }

        @Override
        public String toString() {
            return "Secret[***]";
        }
    }

    /** No Value on purpose: the line of the Placeholder is left out. */
    record Omit() implements Value {}

    static Value text(String text) {
        return new Text(text);
    }

    static Value multiLineText(String text) {
        return new MultiLineText(text);
    }

    static Value money(BigDecimal amount) {
        return new Money(amount);
    }

    static Value date(LocalDate date) {
        return new Date(date);
    }

    static Value month(YearMonth month) {
        return new Month(month);
    }

    static Value label(String key) {
        return new Label(key);
    }

    static Value secret(String text) {
        return new Secret(text);
    }

    static Value omit() {
        return new Omit();
    }
}
