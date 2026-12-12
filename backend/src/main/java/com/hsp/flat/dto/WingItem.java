package com.hsp.flat.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
/** A wing with the number of its flats and of the flats that have people living in them (F-003 design 3.2). */
public record WingItem(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String code,
        String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long flatCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long occupiedFlatCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version) {}
