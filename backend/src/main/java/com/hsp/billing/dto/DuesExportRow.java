package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One flat of the dues list as a file shows it (F-012 AC-8.3): the wing, the primary owner (null: none) and the amounts of the list. It has no mobile number, no
 * e-mail address and no other name on purpose (AC-8.4).
 *
 * @param oldestDueDate null for a flat that only has an advance
 */
public record DuesExportRow(String wing, String flatLabel, String primaryOwnerName, BigDecimal openingDues, BigDecimal billsOutstanding, BigDecimal totalDues, BigDecimal overdueAmount,
        LocalDate oldestDueDate, int daysOverdue, BigDecimal advance) {

    /** No name and no amount in a log. */
    @Override
    public String toString() {
        return "DuesExportRow";
    }
}
