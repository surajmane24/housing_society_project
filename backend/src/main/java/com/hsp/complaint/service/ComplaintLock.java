package com.hsp.complaint.service;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.tenancy.SocietyContext;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The lock behind which the limits of one person are counted (D-8): complaints now, comments from slice 2 on. <b>Always before the row of a complaint</b>
 * ({@link ComplaintVisibility#findForUpdate}), never after it.
 */
@Component
class ComplaintLock {

    private final AdvisoryLock locks;

    ComplaintLock(AdvisoryLock locks) {
        this.locks = locks;
    }

    /** Until the end of the transaction. */
    void person(UUID member) {
        locks.lock("complaint-person:" + SocietyContext.require() + ":" + member);
    }
}
