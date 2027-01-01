package com.hsp.statement.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The number in the menu (AC-10.4). */
public record OpenLines(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long openLines) {}
