package com.hsp.billing.dto;

import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillStatus;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

/**
 * What the committee looks for in the bills list; every value may be absent (null).
 *
 * @param month        a monthly bill by its billing month, a one-time bill by the month of its bill date (F-006 R-3)
 * @param billDateFrom first bill date, {@code billDateTo} the last one, both included (F-012 AC-4.3): the period of the figure "Billed"
 */
public record BillFilter(YearMonth month, LocalDate billDateFrom, LocalDate billDateTo, UUID wingId, UUID flatId, BillStatus status, BillPaymentStatus paymentStatus, Boolean overdue,
        String search, BillKind kind, UUID chargeId) {

    /** The live bills of these bill dates. No {@code month}: that is the billing month, and a bill can be made in another one. */
    public static BillFilter live(LocalDate from, LocalDate to) {
        return new BillFilter(null, from, to, null, null, BillStatus.ISSUED, null, null, null, null, null);
    }

    /** What somebody typed into the search box may be a name. */
    @Override
    public String toString() {
        return "BillFilter";
    }
}
