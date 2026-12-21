package com.hsp.billing.badexamples;

import com.hsp.billing.entity.FlatDue;
import com.hsp.billing.repository.FlatDueRepository;

/** F-005: a class that is not DuesLedger saves a due, past the settle step and the billing lock. */
public class BadLedgerWriter {

    private final FlatDueRepository dues;

    public BadLedgerWriter(FlatDueRepository dues) {
        this.dues = dues;
    }

    public void write(FlatDue d) {
        dues.save(d);
    }
}
