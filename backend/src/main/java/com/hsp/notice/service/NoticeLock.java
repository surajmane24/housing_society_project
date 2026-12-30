package com.hsp.notice.service;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.limit.SocietyWaits;
import com.hsp.common.tenancy.SocietyContext;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The notice lock of a society (F-008 D-6): the FIRST statement of every write of a notice, so the limits of pinned and Urgent notices, the
 * status and the version are never decided on old data. It lasts until the end of the transaction. Opening a notice does not take it.
 */
@Component
public class NoticeLock {

    private final AdvisoryLock locks;
    private final SocietyWaits waits;

    public NoticeLock(AdvisoryLock locks, SocietyWaits waits) {
        this.locks = locks;
        this.waits = waits;
    }

    public void acquire() {
        UUID society = SocietyContext.require();
        String key = "notice:" + society;
        waits.lock(society, () -> locks.tryLock(key), () -> locks.lock(key));
    }
}
