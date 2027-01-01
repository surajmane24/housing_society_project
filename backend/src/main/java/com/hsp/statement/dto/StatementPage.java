package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** @param gaps of all statements the filter finds, not only of this page */
public record StatementPage(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Statement> items,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<StatementGap> gaps,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int page,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int size,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalItems) {}
