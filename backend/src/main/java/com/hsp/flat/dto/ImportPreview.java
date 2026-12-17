package com.hsp.flat.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * The check of an import file (S-17): nothing is saved. {@code errors} and {@code warnings} hold the first 500 each; the counts are
 * complete. {@code fileHash} is the SHA-256 of the file in hex: the import sends it back and a different file is refused.
 */
public record ImportPreview(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) String fileName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String fileHash,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> ignoredSheets,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ImportCounts counts,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int errorCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int warningCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<RowMessage> errors,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<RowMessage> warnings,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean canImport) {}
