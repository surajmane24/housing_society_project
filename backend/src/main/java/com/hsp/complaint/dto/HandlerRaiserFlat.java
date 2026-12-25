package com.hsp.complaint.dto;

import com.hsp.flat.entity.LinkRelation;
import io.swagger.v3.oas.annotations.media.Schema;

/** A current flat of the raiser with his relation to it. */
public record HandlerRaiserFlat(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String label,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LinkRelation relation) {}
