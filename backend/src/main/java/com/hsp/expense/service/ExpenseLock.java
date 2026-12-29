package com.hsp.expense.service;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.limit.SocietyWaits;
import com.hsp.common.tenancy.SocietyContext;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The expense lock of a society (F-007 design 5.3, C-3): the first statement of every expense write and of the change of the approval setting,
 * so nothing is decided on old data. It waits (a write takes milliseconds: the storage is never called inside; at most a few requests wait, {@link SocietyWaits}) and lasts until the end of the
 * transaction. The setting change takes the society lock before it, never after.
 */
@Component
public class ExpenseLock {

    private final AdvisoryLock locks;
    private final SocietyWaits waits;

    public ExpenseLock(AdvisoryLock locks, SocietyWaits waits) {
        this.locks = locks;
        this.waits = waits;
    }

    public void acquire() {
        UUID society = SocietyContext.require();
        String key = "expense:" + society;
        waits.lock(society, () -> locks.tryLock(key), () -> locks.lock(key));
    }
}
