package com.hsp.statement.reading;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One row of a statement as HSP read it. With a {@code problem} it is skipped and counted with its reason (AC-3.1).
 *
 * @param rowNumber as a person sees it in the file, from 1
 * @param text the bank text with single spaces and without control characters
 * @param moneyIn greater than zero, or null
 * @param reference the value of the reference column as it stands
 * @param balance negative when overdrawn
 */
public record ReadRow(int rowNumber, LocalDate date, String text, BigDecimal moneyIn, BigDecimal moneyOut, String reference, BigDecimal balance, Problem problem) {

    public enum Problem {
        NO_DATE, TOTAL_ROW,
        /** A dated row without money, such as the opening balance. */
        NO_AMOUNT,
        NOT_READABLE,
        /** A formula or error cell; nothing is ever worked out (AC-3.5). */
        FORMULA
    }

    public boolean isMoneyIn() {
        return problem == null && moneyIn != null;
    }

    /** Without the values, so that none of them reaches a log (AC-11.5). */
    @Override
    public String toString() {
        return "ReadRow[" + rowNumber + ", " + (problem == null ? moneyIn != null ? "in" : "out" : problem) + "]";
    }
}
