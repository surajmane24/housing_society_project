package com.hsp.notice.dto;

import com.hsp.common.storage.FileKind;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** A file of a notice in the contract. Until T-19 (slice 4) no notice has one, so nothing makes this record. */
public record NoticeFileView(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FileKind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int sizeBytes,
        @Schema(description = "Pixels; absent for a PDF") Integer width,
        @Schema(description = "Pixels; absent for a PDF") Integer height,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int position) {}
