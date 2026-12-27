package com.hsp.common.limit;

import com.hsp.common.audit.AuditAction;
import java.time.Duration;

/**
 * One limit per person.
 *
 * @param name in the answer as {@code limit}, so that a client can tell the limits apart; also the last part of the message key {@code
 *             error.RATE_LIMITED.<name>}
 * @param action what is counted ({@code action_attempt.action})
 * @param noted the row that remembers that the refusal was recorded, so that there is one audit row per window
 * @param audit the event of the refusal (AC-14.6)
 */
public record ActionLimit(String name, String action, String noted, AuditAction audit, int most, Duration window) {

    public ActionLimit {
        if (most < 1 || window.compareTo(Duration.ofHours(24)) > 0) {
            throw new IllegalArgumentException("A limit is at least 1 in at most 24 hours; older rows are purged");
        }
    }
}
