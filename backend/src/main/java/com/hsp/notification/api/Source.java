package com.hsp.notification.api;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** Glossary "Source": the record that caused a Notification (kind + id); used for "Open" and in request keys. */
public record Source(String kind, UUID id) {

    private static final Pattern KIND = Pattern.compile("^[A-Z][A-Z0-9_]{1,29}$");

    public Source {
        Objects.requireNonNull(id, "id");
        if (kind == null || !KIND.matcher(kind).matches()) {
            throw new IllegalArgumentException("Source kind must match " + KIND.pattern() + ": " + kind);
        }
    }

    public static Source of(String kind, UUID id) {
        return new Source(kind, id);
    }
}
