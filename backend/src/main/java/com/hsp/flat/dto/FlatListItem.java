package com.hsp.flat.dto;

import com.hsp.flat.entity.FlatType;
import com.hsp.flat.entity.FlatUse;
import java.math.BigDecimal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
/** One row of the flat list (F-003 design 3.3). Owner and tenant names come with the households (T-23). */
public record FlatListItem(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String label,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID wingId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int floor,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FlatType type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FlatUse use,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal area,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Occupancy occupancy,
        String primaryOwnerName,
        String tenantName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean agreementExpired,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version) {}
