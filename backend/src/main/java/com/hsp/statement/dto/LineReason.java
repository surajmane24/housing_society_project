package com.hsp.statement.dto;

import com.hsp.statement.matching.Sign;
import io.swagger.v3.oas.annotations.media.Schema;

/** Why HSP means a flat. {@code detail}: the label, the number of the flat or the bill number that the sign found; null for the others. */
public record LineReason(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Sign sign,
        String detail) {}
