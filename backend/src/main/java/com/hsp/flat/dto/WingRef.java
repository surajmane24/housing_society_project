package com.hsp.flat.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
/** The wing of a flat, as shown on the flat. */
public record WingRef(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String code,
        String name) {}
