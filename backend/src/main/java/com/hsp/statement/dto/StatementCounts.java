package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The lines of a statement by state, counted at each request.
 *
 * @param noMatch with "Date not allowed" (N-12)
 * @param done {@code recorded + alreadyRecorded}
 * @param open {@code matched + check + noMatch}
 */
public record StatementCounts(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long matched,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long check,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long noMatch,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long done,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long setAside,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long recorded,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long alreadyRecorded,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long open) {}
