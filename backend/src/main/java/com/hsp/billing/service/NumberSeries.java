package com.hsp.billing.service;

import com.hsp.billing.entity.BillSequence;
import com.hsp.billing.entity.SeriesKind;
import com.hsp.billing.repository.BillSequenceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gapless numbers per society, series (bill or receipt) and financial year (BR-11, BR-12). The sequence row commits or rolls back
 * with the bills or the payment that use the numbers, so no number is lost. Only while the billing lock is held.
 */
@Service
public class NumberSeries {

    public static final int LAST = 999_999;

    /** The year has fewer numbers left than asked for. */
    public static class LimitReached extends RuntimeException {
        public LimitReached() {
            super("The numbers of this series are used up", null, false, false);
        }
    }

    private final BillSequenceRepository sequences;
    private final BillingLock lock;

    public NumberSeries(BillSequenceRepository sequences, BillingLock lock) {
        this.sequences = sequences;
        this.lock = lock;
    }

    /** Takes {@code count} numbers and returns the first. @throws LimitReached when the year would pass 999,999 */
    @Transactional(propagation = Propagation.MANDATORY)
    public int take(SeriesKind series, String financialYear, int count) {
        lock.requireHeld();
        BillSequence seq = sequences.findBySeriesAndFinancialYear(series, financialYear).orElseGet(() -> {
            BillSequence n = new BillSequence();
            n.setSeries(series);
            n.setFinancialYear(financialYear);
            n.setLastNumber(0);
            return n;
        });
        if ((long) seq.getLastNumber() + count > LAST) {
            throw new LimitReached();
        }
        int first = seq.getLastNumber() + 1;
        seq.setLastNumber(seq.getLastNumber() + count);
        sequences.saveAndFlush(seq);
        return first;
    }
}
