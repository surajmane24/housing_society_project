package com.hsp.billing.service;

import com.hsp.billing.entity.RunFailure;

/** A run stopped for a reason that is recorded on the FAILED run row (design 3.1). Rolls the run's transaction back. */
public class BillingFailure extends RuntimeException {

    private final transient RunFailure code;
    private final String flatLabel;

    public BillingFailure(RunFailure code, String flatLabel) {
        super(code.name());
        this.code = code;
        this.flatLabel = flatLabel;
    }

    public RunFailure code() {
        return code;
    }

    public String flatLabel() {
        return flatLabel;
    }
}
