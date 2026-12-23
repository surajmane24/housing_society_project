package com.hsp.expense.dto;

import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpensePaymentMode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The form of an expense (F-007 design 3). Only the number of files is checked here, before anything else and without looking at the elements
 * (AC-9.7, B-051). Every other rule is in {@code ExpenseRules}, so the person sees all field errors at once (AC-1.4); that is also why category
 * and payment mode arrive as text.
 *
 * @param fileIds the wanted files of the expense, uploaded before
 */
public record ExpenseForm(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate expenseDate,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, implementation = ExpenseCategory.class) String category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 2, maxLength = 100) String vendor,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount,
        @Schema(maxLength = 200) String description,
        @Schema(maxLength = 30) String billNumber,
        @Schema(implementation = ExpensePaymentMode.class) String paymentMode,
        @Schema(maxLength = 35) String paymentReference,
        @Size(max = 5, message = "{validation.fileCount}") List<UUID> fileIds) {

    /** No vendor, amount or text: this may end up in a log (design 7.3). */
    @Override
    public String toString() {
        return "ExpenseForm";
    }
}
