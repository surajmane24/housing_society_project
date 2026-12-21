package com.hsp.notification.api;

import com.hsp.common.security.Role;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Glossary "Category", contributed as a bean by the owning module (D-9). {@code mandatory}: push and e-mail cannot be switched off
 * (BR-10). {@code defaultOn}: the switch when the person never changed it (promotional Categories must be false, BR-19).
 * {@code shownTo}: the roles that see the Category in their settings (AC-9.6).
 */
public record NotificationCategory(String code, boolean mandatory, boolean defaultOn, Set<Role> shownTo) {

    static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]{1,39}$");

    public NotificationCategory {
        if (code == null || !CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("Category code must match " + CODE.pattern() + ": " + code);
        }
        Objects.requireNonNull(shownTo, "shownTo");
        shownTo = shownTo.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(shownTo));
        if (mandatory && !defaultOn) {
            throw new IllegalArgumentException("A mandatory Category is always on: " + code);
        }
    }

    public static NotificationCategory of(String code, boolean mandatory, boolean defaultOn, Set<Role> shownTo) {
        return new NotificationCategory(code, mandatory, defaultOn, shownTo);
    }
}
