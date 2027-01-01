package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** @param label null when the flat was deleted */
public record StatementFlat(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        String label) {}
