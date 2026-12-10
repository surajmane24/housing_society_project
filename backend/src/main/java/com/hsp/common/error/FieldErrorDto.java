package com.hsp.common.error;

/** One invalid field in a validation problem (AC-5.2): the message key and the text in the request's language. */
public record FieldErrorDto(String field, String messageKey, String message) {}
