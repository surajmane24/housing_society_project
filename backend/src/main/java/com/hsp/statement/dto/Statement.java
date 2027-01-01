package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** An uploaded statement (US-6, US-10). {@code lines} are its money-in lines that were new; {@code alreadyKnownAtUpload} came in an earlier file. */
public record Statement(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BankAccountRef bankAccount,
        LocalDate periodFrom,
        LocalDate periodTo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String fileName,
        String uploadedByName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant uploadedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long lines,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal linesSum,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int alreadyKnownAtUpload,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) StatementCounts counts,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ReadyToRecord ready,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version) {}
