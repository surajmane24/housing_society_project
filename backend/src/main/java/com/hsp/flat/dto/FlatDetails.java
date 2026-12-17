package com.hsp.flat.dto;

import com.hsp.flat.entity.FlatType;
import com.hsp.flat.entity.FlatUse;
import com.hsp.society.entity.AreaBasis;
import java.math.BigDecimal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
/**
 * One flat with its data (F-003 design 3.3). The owner household is the current owners and their family; the tenant household is the current tenancy, or null.
 */
public record FlatDetails(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String label,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) WingRef wing,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String number,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int floor,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FlatType type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FlatUse use,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal area,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) AreaBasis areaBasis,
        String shareCertificateNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean ownerLivesHere,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Occupancy occupancy,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean hasHistory,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OwnerHousehold ownerHousehold,
        TenantHousehold tenantHousehold) {}
