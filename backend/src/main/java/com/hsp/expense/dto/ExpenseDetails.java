package com.hsp.expense.dto;

import com.hsp.expense.entity.ExpenseCategory;
import com.hsp.expense.entity.ExpensePaymentMode;
import com.hsp.expense.entity.ExpenseStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Everything the committee sees of an expense (AC-3.4). The history has names of persons, never their ids; a rejection stays in it when the
 * expense was sent again (AC-4.3).
 *
 * @param counted    whether it is in the totals (BR-11)
 * @param allowed    what the caller may do now; the server checks again when he does it
 * @param waitingFor {@code OTHERS} when the caller himself sent this waiting expense, otherwise absent (AC-6.2)
 * @param senderName while the expense waits or is rejected: the only person who can change it
 */
public record ExpenseDetails(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ExpenseStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean counted,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate expenseDate,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ExpenseCategory category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String vendor,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount,
        String description,
        String billNumber,
        ExpensePaymentMode paymentMode,
        String paymentReference,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ExpenseFileView> files,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String enteredBy,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant enteredAt,
        String changedBy,
        Instant changedAt,
        String sentBy,
        Instant sentAt,
        String approvedBy,
        Instant approvedAt,
        String rejectedBy,
        Instant rejectedAt,
        String rejectReason,
        String cancelledBy,
        Instant cancelledAt,
        String cancelReason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ExpenseActions allowed,
        ExpenseWaitingFor waitingFor,
        String senderName) {

    /** No vendor, amount or text: this may end up in a log (design 7.3). */
    @Override
    public String toString() {
        return "ExpenseDetails[" + id + "]";
    }
}
