package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** What the status allows the raiser now. The server checks again at each step. */
public record ResidentActions(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean comment,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean confirm,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean notSolved,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean withdraw,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean rate) {}
