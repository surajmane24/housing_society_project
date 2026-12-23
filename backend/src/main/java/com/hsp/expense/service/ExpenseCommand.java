package com.hsp.expense.service;

import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpensePaymentMode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The cleaned form of an expense: texts trimmed, empty texts null, the amount with two decimals. It is valid only when
 * {@link ExpenseRules#validate} finds nothing.
 *
 * @param unknownChoices the fields ({@code category}, {@code paymentMode}) whose text is none of the choices; their value is null here
 */
record ExpenseCommand(LocalDate expenseDate, ExpenseCategory category, String vendor, BigDecimal amount, String description, String billNumber,
        ExpensePaymentMode paymentMode, String paymentReference, List<UUID> fileIds, List<String> unknownChoices) {

    /** No vendor, amount or text: this may end up in a log (design 7.3). */
    @Override
    public String toString() {
        return "ExpenseCommand";
    }
}
