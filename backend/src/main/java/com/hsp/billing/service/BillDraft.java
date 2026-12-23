package com.hsp.billing.service;

import com.hsp.billing.entity.BillLineSource;
import com.hsp.billing.entity.ChargeMethod;
import com.hsp.flat.entity.FlatUse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A bill that is planned but not yet numbered (ADR-013): every planner (monthly, one-time charges) hands
 * these to {@code ChargeService.issue}. Lines are in print order; the late fee (F-005) is its own part and becomes the last line.
 */
public record BillDraft(UUID flatId, UUID wingId, String label, FlatUse use, BigDecimal area, List<String> billedTo, List<LineDraft> lines, LateFeeDraft lateFee) {

    /** One line: where it comes from (a head, or a one-time charge without a head), the name to print, the rate and quantity used, and the amount. */
    public record LineDraft(UUID headId, String headName, ChargeMethod method, BigDecimal rate, BigDecimal quantity, BigDecimal amount, BillLineSource source) {

        /** A line of a charge head. */
        public LineDraft(UUID headId, String headName, ChargeMethod method, BigDecimal rate, BigDecimal quantity, BigDecimal amount) {
            this(headId, headName, method, rate, quantity, amount, BillLineSource.CHARGE_HEAD);
        }
    }

    /** One late bill inside a late fee: how many days up to which day, what the fee is so far, what was charged before, and what is charged now. */
    public record LateFeeItem(UUID lateBillId, String billNumber, int days, LocalDate countedTo, BigDecimal dueSoFar, BigDecimal alreadyCharged, BigDecimal amount) {}

    /** The "Late fee" line of the new bill: the sum and its breakdown. */
    public record LateFeeDraft(BigDecimal amount, List<LateFeeItem> items) {}

    /** A bill without a late fee. */
    public BillDraft(UUID flatId, UUID wingId, String label, FlatUse use, BigDecimal area, List<String> billedTo, List<LineDraft> lines) {
        this(flatId, wingId, label, use, area, billedTo, lines, null);
    }

    /** Charges and late fee together: what the bill adds up to. */
    public BigDecimal total() {
        BigDecimal charges = lines.stream().map(LineDraft::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return lateFee == null ? charges : charges.add(lateFee.amount());
    }
}
