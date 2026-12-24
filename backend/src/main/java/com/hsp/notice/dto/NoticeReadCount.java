package com.hsp.notice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** "Read by x of y people" in the list of all notices (AC-7.1). */
public record NoticeReadCount(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int read,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int readers) {}
