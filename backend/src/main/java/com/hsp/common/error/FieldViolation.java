package com.hsp.common.error;

/** A field problem raised from code (not from Bean Validation): the field and a message key from messages.properties. */
public record FieldViolation(String field, String messageKey) {}
