package com.hsp.flat.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** What an import did (AC-11.4): the counts and how long it took. */
public record ImportResult(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) ImportCounts counts,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long durationMs) {}
