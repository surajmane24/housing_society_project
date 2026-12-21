package com.hsp.billing.goodexamples;

import com.hsp.billing.entity.FlatDue;
import com.hsp.billing.repository.FlatDueRepository;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** F-005: reading the ledger is allowed anywhere; only the write methods are reserved for DuesLedger. */
public class GoodLedgerReader {

    private final FlatDueRepository dues;

    public GoodLedgerReader(FlatDueRepository dues) {
        this.dues = dues;
    }

    public List<FlatDue> open(UUID flat) {
        return dues.openDues(Set.of(flat));
    }
}
