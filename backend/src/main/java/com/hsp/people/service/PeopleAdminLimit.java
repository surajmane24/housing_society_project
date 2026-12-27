package com.hsp.people.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.limit.ActionLimit;
import com.hsp.common.limit.ActionLimiter;
import com.hsp.common.security.CurrentUser;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * F-025 AC-12.7 (B-014): so many administrative actions on people in one hour by one Society Admin: invites (also from the flat screens), renewed
 * invites, changed numbers and changed addresses, counted together. Reading, roles and deactivation are not limited, so an admin at the limit can
 * still run his society and still close an access. The import has its own limits and is not counted.
 */
@Component
public class PeopleAdminLimit {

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
}
