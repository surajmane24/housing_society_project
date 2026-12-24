package com.hsp.notice.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** What a manager may do with the notice now; the server checks again when it is done. {@code addFiles} and {@code removeFiles} are false until T-19. */
public record NoticeActions(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean change,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean publish,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean delete,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean pin,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean unpin,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean withdraw,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean addFiles,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean removeFiles) {}
