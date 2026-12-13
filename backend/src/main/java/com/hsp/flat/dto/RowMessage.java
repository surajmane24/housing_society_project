package com.hsp.flat.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

/**
 * One finding of an import check, for one cell: where it is and which text to show. {@code messageKey} is a translation key
 * ({@code import.errors.*} or {@code import.warnings.*}) so the screen shows it in the language of the person (AC-11.2); {@code params}
 * hold short values for the text. Content of a cell is shortened to 50 characters before it goes in.
 */
public record RowMessage(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String sheet,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int row,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String column,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String messageKey,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Map<String, String> params) {}
