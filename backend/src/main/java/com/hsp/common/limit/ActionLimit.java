package com.hsp.common.limit;

import com.hsp.common.audit.AuditAction;
import java.time.Duration;

/**
 * One limit of one person, or of a whole society.
 *
 * @param name    in the answer as {@code limit}, so that a client can tell the limits apart
 * @param action  what is counted ({@code action_attempt.action})
 * @param noted   the row that remembers that the refusal was recorded, so that there is one audit row per window; null: nothing is refused, only counted
 * @param audit   the event of the refusal (AC-14.6); null as {@code noted}
 * @param scope   whose actions are counted together
 * @param textKey the message key of the text for the person
 */
public record ActionLimit(String name, String action, String noted, AuditAction audit, int most, Duration window, Scope scope, String textKey) {

    public enum Scope { PERSON, SOCIETY }

    public ActionLimit {
        if (most < 1 || window.isNegative() || window.isZero() || window.compareTo(Duration.ofHours(24)) > 0) {
            throw new IllegalArgumentException("A limit is at least 1 in at most 24 hours; older rows are purged");
        }
    }

    /** A limit of one person with a text of its own: {@code error.RATE_LIMITED.<name>}. */
    public ActionLimit(String name, String action, String noted, AuditAction audit, int most, Duration window) {
        this(name, action, noted, audit, most, window, Scope.PERSON, "error.RATE_LIMITED." + name);
    }

    boolean ofSociety() {
        return scope == Scope.SOCIETY;
    }
}
