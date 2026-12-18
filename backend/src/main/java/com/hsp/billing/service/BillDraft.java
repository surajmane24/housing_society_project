package com.hsp.billing.service;

import com.hsp.billing.entity.ChargeMethod;
import com.hsp.flat.entity.FlatUse;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * A bill that is planned but not yet numbered (ADR-013): every planner (monthly now, one-time charges and penalties later) hands
 * these to {@code ChargeService.issue}. Lines are in print order.
 */
public record BillDraft(UUID flatId, UUID wingId, String label, FlatUse use, BigDecimal area, List<String> billedTo, List<LineDraft> lines) {

    /** One line: the head it copies from, the rate and quantity used, and the amount. */
    public record LineDraft(UUID headId, String headName, ChargeMethod method, BigDecimal rate, BigDecimal quantity, BigDecimal amount) {}

    public BigDecimal total() {
        return lines.stream().map(LineDraft::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
