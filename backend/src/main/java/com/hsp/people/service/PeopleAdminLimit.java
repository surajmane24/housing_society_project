package com.hsp.people.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.limit.ActionLimit;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** F-025 AC-12.7: so many administrative actions on people in one hour by one Society Admin. */
@Component
public class PeopleAdminLimit {

    private final ActionLimit limit;

    public PeopleAdminLimit(@Value("${hsp.people.admin-actions-per-hour:50}") int most) {
        this.limit = new ActionLimit("ADMIN_ACTIONS", "PEOPLE_ADMIN", "PEOPLE_ADMIN_NOTED", AuditAction.ADMIN_LIMIT_REACHED, most, Duration.ofHours(1));
    }

    public ActionLimit limit() {
        return limit;
    }
}
