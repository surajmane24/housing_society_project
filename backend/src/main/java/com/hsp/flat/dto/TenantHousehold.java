package com.hsp.flat.dto;

import com.hsp.flat.entity.PoliceVerification;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The current tenancy of a flat: dates, agreement, police verification and its people (AC-6.1, 6.5). {@code version} is the tenancy's. */
public record TenantHousehold(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID tenancyId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LocalDate movedInOn,
        LocalDate agreementStart, LocalDate agreementEnd,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean agreementExpired,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PoliceVerification policeVerification,
        LocalDate policeVerifiedOn,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<LinkView> members) {}
