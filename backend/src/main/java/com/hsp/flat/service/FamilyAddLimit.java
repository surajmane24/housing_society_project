package com.hsp.flat.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.limit.ActionLimit;
import com.hsp.common.limit.ActionLimiter;
import com.hsp.common.security.CurrentUser;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * F-025 AC-12.8, 12.9 (B-017): how often one resident may add family members in 24 hours: so many refused tries and so many added people. The answer
 * about a number (F-003 D-1) stays, but nobody can try out many numbers any more. Both limits answer alike.
 */
@Component
class FamilyAddLimit {

    private final ActionLimiter limiter;
    private final AuditLog audit;
    private final ActionLimit refused;
    private final ActionLimit added;

    FamilyAddLimit(ActionLimiter limiter, AuditLog audit, @Value("${hsp.flat.family-refused-per-day:5}") int refusedPerDay,
            @Value("${hsp.flat.family-added-per-day:10}") int addedPerDay) {
        this.limiter = limiter;
        this.audit = audit;
        this.refused = limit("FAMILY_REFUSED", refusedPerDay);
        this.added = limit("FAMILY_ADDED", addedPerDay);
    }

    private static ActionLimit limit(String action, int most) {
        return new ActionLimit("FAMILY_ADD", action, "FAMILY_NOTED", AuditAction.FAMILY_ADD_LIMIT_REACHED, most, Duration.ofHours(24));
    }

    /** Before the number or the address is looked at, under the society lock: at the limit every number gets the same answer. */
    void requireRoom(CurrentUser caller) {
        limiter.requireRoom(caller.societyId(), caller.memberId(), refused, added);
    }

    void countAdded(CurrentUser caller) {
        limiter.count(caller.societyId(), caller.memberId(), added);
    }

    /** The transaction must be committed although the answer is an error. The record holds the reason only, never the number or the address. */
    void countRefused(CurrentUser caller, ErrorCode reason) {
        limiter.count(caller.societyId(), caller.memberId(), refused);
        audit.record(AuditAction.FAMILY_ADD_REFUSED, caller.societyId(), new AuditLog.Target("member", caller.memberId()), Map.of("reason", reason.name()));
    }
}
