package com.hsp.people.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.limit.ActionLimit;
import com.hsp.common.limit.ActionLimiter;
import com.hsp.common.security.CurrentUser;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * F-025 AC-12.7 (B-014): so many administrative actions on people in one hour by one Society Admin: invites (also from the flat screens), renewed
 * invites, changed numbers and changed addresses, counted together. Reading, roles and deactivation are not limited, so an admin at the limit can
 * still run his society and still close an access. The import has its own limits and is not counted.
 *
 * <p>B-094: a try that is refused because of the data that is there already counts, too, and leaves a record: otherwise an admin could ask about any number of
 * people without a limit. A mistake in the request (format, old version) is not counted.
 */
@Component
public class PeopleAdminLimit {

    /** What was tried, for the record. */
    public enum Kind { INVITE, NUMBER, ADDRESS }

    /** The refusals that say something about other people. */
    private static final Set<ErrorCode> COUNTED = Set.of(ErrorCode.MOBILE_IN_USE, ErrorCode.MOBILE_NOT_AVAILABLE, ErrorCode.EMAIL_SHARE_LIMIT,
            ErrorCode.EMAIL_COMMITTEE_SHARED);

    private final ActionLimiter limiter;
    private final ActionLimit limit;

    public PeopleAdminLimit(ActionLimiter limiter, @Value("${hsp.people.admin-actions-per-hour:50}") int most) {
        this.limiter = limiter;
        this.limit = new ActionLimit("ADMIN_ACTIONS", "PEOPLE_ADMIN", "PEOPLE_ADMIN_NOTED", AuditAction.ADMIN_LIMIT_REACHED, most, Duration.ofHours(1));
    }

    /** Counts one action in the transaction of the action, under the society lock. Before the number or address of the request is looked at, so the refusal tells nothing about it. */
    public void take(CurrentUser admin) {
        limiter.take(admin.societyId(), admin.memberId(), limit);
    }

    /** The action that was counted by {@link #take} is refused, which undoes the count: it is counted and recorded again after the roll-back. The caller throws. */
    public void refused(CurrentUser admin, Kind kind, HspException refusal) {
        if (COUNTED.contains(refusal.code())) {
            refusal.recordAfterRollback(() -> limiter.countRefused(admin.societyId(), admin.memberId(), limit, AuditAction.ADMIN_ACTION_REFUSED,
                    Map.of("kind", kind.name())));
        }
    }
}
