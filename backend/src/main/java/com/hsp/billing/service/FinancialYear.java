package com.hsp.billing.service;

import java.time.LocalDate;

/** The Indian financial year (April to March) and the bill number text (BR-12). Pure and static. */
public final class FinancialYear {

    private FinancialYear() {}

    /** {@code 2026-12-01 -> "2026-27"}, {@code 2027-03-31 -> "2026-27"}, {@code 2027-04-01 -> "2027-28"}, {@code 2099-04-01 -> "2099-00"}. */
    public static String of(LocalDate billDate) {
        int start = billDate.getMonthValue() >= 4 ? billDate.getYear() : billDate.getYear() - 1;
        return "%d-%02d".formatted(start, (start + 1) % 100);
    }

    /** {@code ("2026-27", 123) -> "2026-27/000123"}. */
    public static String format(String financialYear, int numberInYear) {
        return "%s/%06d".formatted(financialYear, numberInYear);
    }
}
