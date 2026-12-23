package com.hsp.expense.dto;

import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpensePaymentMode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** A change of an expense: the whole form as it shall be, and the version the person saw (AC-4.7). The rules are those of {@link ExpenseForm}. */
public record ExpenseChange(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate expenseDate,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, implementation = ExpenseCategory.class) String category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 2, maxLength = 100) String vendor,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount,
        @Schema(maxLength = 200) String description,
        @Schema(maxLength = 30) String billNumber,
        @Schema(implementation = ExpensePaymentMode.class) String paymentMode,
        @Schema(maxLength = 35) String paymentReference,
        @Size(max = 5, message = "{validation.fileCount}") List<UUID> fileIds,
        @NotNull(message = "{validation.required}") Long version) {

    public ExpenseForm form() {
        return new ExpenseForm(expenseDate, category, vendor, amount, description, billNumber, paymentMode, paymentReference, fileIds);
    }

    /** No vendor, amount or text: this may end up in a log (design 7.3). */
    @Override
    public String toString() {
        return "ExpenseChange[version " + version + "]";
    }
}
