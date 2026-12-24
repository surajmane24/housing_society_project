package com.hsp.notice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * "Read by x of y people · a of b flats" (AC-11.1), for the committee only. The people are the readers of the society now.
 *
 * @param readBeforeUpdate how many of {@code read} have not opened the notice since its last change (AC-11.3)
 * @param flats            flats with at least one reader
 * @param flatsRead        flats of which at least one current resident has read it
 */
public record NoticeReadSummary(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int readers,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int read,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int readBeforeUpdate,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int flats,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int flatsRead) {}
