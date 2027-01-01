package com.hsp.statement.dto;

import com.hsp.statement.entity.SetAsideReason;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

public record LineSetAside(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SetAsideReason reason,
        String note,
        String byName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant at) {}
