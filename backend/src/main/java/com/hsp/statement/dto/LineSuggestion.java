package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** One of at most three flats a line may be for, the best first. */
public record LineSuggestion(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) StatementFlat flat,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<LineReason> reasons) {}
