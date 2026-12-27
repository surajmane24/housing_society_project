package com.hsp.common.limit;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;

/** The refusal of an {@link ActionLimiter}: 429 with {@code limit} and {@code retryAfterSeconds}. It is recorded once per window after the rollback. */
final class ActionLimitReached extends HspException {

    private final transient Runnable record;

    ActionLimitReached(ActionLimit limit, long retryAfterSeconds, Runnable record) {
        super(ErrorCode.RATE_LIMITED, "Limit " + limit.name() + " reached");
        this.record = record;
        withDetail("error.RATE_LIMITED." + limit.name());
        with("limit", limit.name());
        with("retryAfterSeconds", retryAfterSeconds);
    }

    @Override
    protected void afterRollback() {
        record.run();
    }
}
