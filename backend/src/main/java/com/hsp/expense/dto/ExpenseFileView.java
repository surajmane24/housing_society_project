package com.hsp.expense.dto;

import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.StoredFileInfo;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** A bill file of an expense; {@code position} is its place, 1 to 5, and part of the name of the download. */
public record ExpenseFileView(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FileKind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int sizeBytes,
        @Schema(description = "Pixels; absent for a PDF") Integer width,
        @Schema(description = "Pixels; absent for a PDF") Integer height,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int position) {

    public static ExpenseFileView of(StoredFileInfo f) {
        return new ExpenseFileView(f.id(), f.kind(), f.sizeBytes(), f.width(), f.height(), f.position());
    }
}
