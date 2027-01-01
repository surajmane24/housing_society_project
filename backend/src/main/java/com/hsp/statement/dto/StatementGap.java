package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

/** AC-10.2: no statement of this bank account has a line from the first to the last of these days. */
public record StatementGap(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID bankAccountId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate from,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate to) {}
