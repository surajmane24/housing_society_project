package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** One row of the file as it stands, each cell cut to 120 characters; empty rows of the file are left out, so the number matters. */
public record RawRow(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int rowNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> cells) {

    @Override
    public String toString() {
        return "RawRow[" + rowNumber + "]";
    }
}
