package com.hsp.common.error;

import java.util.Map;
import java.util.Optional;

/**
 * Database constraint name to answer (SEC-28). A unique index that a race can hit gives a clear, neutral answer instead of a
 * plain 409 {@code CONFLICT}, and the handler logs only the constraint name, never the text of the database (which names the
 * value, for example a mobile number). Every new unique index that a user can hit adds one line here (F-003 adds its own).
 *
 * @param code  the error code of the answer
 * @param field the request field the problem belongs to, or null
 */
public record ConstraintErrors(ErrorCode code, String field) {

    private static final Map<String, ConstraintErrors> KNOWN = Map.of(
            "ux_person_mobile", new ConstraintErrors(ErrorCode.MOBILE_NOT_AVAILABLE, null),
            "ux_wing_code", new ConstraintErrors(ErrorCode.DUPLICATE_VALUE, "code"),
            "ux_flat_number", new ConstraintErrors(ErrorCode.DUPLICATE_VALUE, "number"),
            // F-003 slice B: a race between two admins on the same household or flat
            "ux_flat_link_current", new ConstraintErrors(ErrorCode.ALREADY_LINKED, null),
            "ux_flat_link_primary", new ConstraintErrors(ErrorCode.CONCURRENT_MODIFICATION, null),
            "ux_tenancy_current", new ConstraintErrors(ErrorCode.TENANCY_EXISTS, null));

    /** The answer for a constraint name, if it is known (names are compared in lower case). */
    public static Optional<ConstraintErrors> lookup(String constraintName) {
        if (constraintName == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(KNOWN.get(constraintName.toLowerCase(java.util.Locale.ROOT)));
    }
}
