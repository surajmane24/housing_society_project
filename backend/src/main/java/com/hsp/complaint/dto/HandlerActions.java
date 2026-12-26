package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** What the status allows a handler now. The server checks again at each step. */
public record HandlerActions(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean assign,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean workGivenTo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean start,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean resolve,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean reopen,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean changeCategory,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean reply,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean note,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean remove) {}
