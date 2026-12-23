package com.hsp.expense.dto;

import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.StoredFileInfo;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** An uploaded file that no expense uses yet: the id goes into {@code fileIds} of the save. Sizes are those of the stored file. */
public record UploadedExpenseFile(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FileKind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int sizeBytes,
        @Schema(description = "Pixels; absent for a PDF") Integer width,
        @Schema(description = "Pixels; absent for a PDF") Integer height) {

    public static UploadedExpenseFile of(StoredFileInfo f) {
        return new UploadedExpenseFile(f.id(), f.kind(), f.sizeBytes(), f.width(), f.height());
    }
}
