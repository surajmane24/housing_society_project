package com.hsp.notice.dto;

import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.StoredFileInfo;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** A picture or PDF of a notice; {@code position} is its place, 1 to 5, and part of the name of the download. */
public record NoticeFileView(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FileKind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int sizeBytes,
        @Schema(description = "Pixels; absent for a PDF") Integer width,
        @Schema(description = "Pixels; absent for a PDF") Integer height,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int position) {

    public static NoticeFileView of(StoredFileInfo f) {
        return new NoticeFileView(f.id(), f.kind(), f.sizeBytes(), f.width(), f.height(), f.position());
    }
}
