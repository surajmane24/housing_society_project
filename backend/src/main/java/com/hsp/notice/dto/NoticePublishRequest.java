package com.hsp.notice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Publish the draft in the version the person saw. The Urgent mark cannot be changed later (AC-4.7). */
public record NoticePublishRequest(
        @NotNull(message = "{validation.required}") Long version,
        @Schema(description = "Absent = not urgent") Boolean urgent) {}
