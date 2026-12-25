package com.hsp.complaint.dto;

import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.StoredFileInfo;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** An uploaded photo that nothing uses yet: the id goes into {@code photoIds} of a complaint, a comment or a note. Sizes are those of the stored picture. */
public record UploadedComplaintPhoto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"JPEG", "PNG"}) FileKind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int width,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int height) {

    public static UploadedComplaintPhoto of(StoredFileInfo f) {
        return new UploadedComplaintPhoto(f.id(), f.kind(), f.width(), f.height());
    }
}
