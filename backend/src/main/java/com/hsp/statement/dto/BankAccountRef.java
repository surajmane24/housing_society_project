package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** The bank account of a statement, also one that is switched off now. */
public record BankAccountRef(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String last4) {}
