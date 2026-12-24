package com.hsp.notice.dto;

import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.StoredFileInfo;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** An uploaded file that no notice uses yet: the id goes into {@code fileIds} of the save. Sizes are those of the stored file. */
public record UploadedNoticeFile(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FileKind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int sizeBytes,
        @Schema(description = "Pixels; absent for a PDF") Integer width,
        @Schema(description = "Pixels; absent for a PDF") Integer height) {

    public static UploadedNoticeFile of(StoredFileInfo f) {
        return new UploadedNoticeFile(f.id(), f.kind(), f.sizeBytes(), f.width(), f.height());
    }
}
