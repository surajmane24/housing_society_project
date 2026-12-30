package com.hsp.report.badexamples;

import com.hsp.expense.entity.Expense;
import java.math.BigDecimal;

/** F-012 (ADR-018): a report that adds up entities. */
public class BadEntityReport {

    public BigDecimal amount(Expense expense) {
        return expense.getAmount();
    }
}
