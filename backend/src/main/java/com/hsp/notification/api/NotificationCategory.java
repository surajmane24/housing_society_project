package com.hsp.notification.api;

import com.hsp.common.security.Role;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Glossary "Category", contributed as a bean by the owning module (D-9). {@code mandatory}: push and e-mail cannot be switched off
 * (BR-10). {@code defaultOn}: the switch when the person never changed it (promotional Categories must be false, BR-19).
 * {@code shownTo}: the roles that see the Category in their settings (AC-9.6). {@code relationBound} (Manager ruling 4a, R-6a): an
 * Inbox item of this Category about a flat stays visible only while the person has a current link to that flat with one of the
 * relations he was selected by (what a person sees follows his role now, F-005 SEC-1); other Categories keep BR-17 (any current link).
 */
public record NotificationCategory(String code, boolean mandatory, boolean defaultOn, Set<Role> shownTo, boolean relationBound) {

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

    /** A Category whose items follow BR-17 (any current link to the flat). */
    public static NotificationCategory of(String code, boolean mandatory, boolean defaultOn, Set<Role> shownTo) {
        return new NotificationCategory(code, mandatory, defaultOn, shownTo, false);
    }

    /** The same Category, relation-bound (R-6a): for Categories whose texts depend on the relation (money figures). */
    public NotificationCategory asRelationBound() {
        return new NotificationCategory(code, mandatory, defaultOn, shownTo, true);
    }
}
