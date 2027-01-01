package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** In the order of the request; the row numbers are 1, 2, and so on. */
public record PreviewRows(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ReadLine> lines) {}
