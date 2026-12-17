package com.hsp.common.error;

import java.util.Map;

/**
 * A field problem raised from code (not from Bean Validation): the field, a message key from messages.properties, and the values
 * that fill the braces of that text, e.g. {@code {min}} and {@code {max}} (F-003/BUG-7).
 */
public record FieldViolation(String field, String messageKey, Map<String, Object> params) {

    public FieldViolation(String field, String messageKey) {
        this(field, messageKey, Map.of());
    }

    /** The text length is outside min..max: the message names both limits. */
    public static FieldViolation size(String field, int min, int max) {
        return new FieldViolation(field, "validation.size", Map.of("min", min, "max", max));
    }
}
