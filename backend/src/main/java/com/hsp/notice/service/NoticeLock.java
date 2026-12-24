package com.hsp.notice.service;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.tenancy.SocietyContext;
import org.springframework.stereotype.Component;

/**
 * The notice lock of a society (F-008 D-6): the FIRST statement of every write of a notice, so the limits of pinned and Urgent notices, the
 * status and the version are never decided on old data. It lasts until the end of the transaction. Opening a notice does not take it.
 */
@Component
public class NoticeLock {

    private final AdvisoryLock locks;

    public NoticeLock(AdvisoryLock locks) {
        this.locks = locks;
    }

    public void acquire() {
        locks.lock("notice:" + SocietyContext.require());
    }
}
