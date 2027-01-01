package com.hsp.statement.dto;

import com.hsp.statement.entity.PartStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;

/** The share of one flat in a line; with a payment once it was recorded, also when that was reversed later. */
public record LinePart(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) StatementFlat flat,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal amount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PartStatus status,
        String receiptNumber,
        UUID paymentId) {}
