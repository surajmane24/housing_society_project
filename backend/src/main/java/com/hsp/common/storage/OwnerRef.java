package com.hsp.common.storage;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The record a file belongs to, e.g. {@code OwnerRef.of("EXPENSE", id)}. The storage does not know what the type means; the feature that
 * owns the type decides who may see the record and with it the file.
 */
public record OwnerRef(String type, UUID id) {

    static final Pattern NAME = Pattern.compile("^[A-Z][A-Z_]{2,29}$");

    public OwnerRef {
        if (type == null || !NAME.matcher(type).matches()) {
            throw new IllegalArgumentException("An owner type is 3 to 30 capital letters or _");
        }
        Objects.requireNonNull(id, "id");
    }

    public static OwnerRef of(String type, UUID id) {
        return new OwnerRef(type, id);
    }
}
