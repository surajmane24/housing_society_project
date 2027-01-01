package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

/** AC-7.7: the line a payment was recorded from. No text of the bank. */
public record PaymentOrigin(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID statementId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID lineId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String bankAccountName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String last4,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate date) {}
