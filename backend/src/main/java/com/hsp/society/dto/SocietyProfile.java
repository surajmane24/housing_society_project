package com.hsp.society.dto;

import com.hsp.society.entity.AreaBasis;
import java.time.LocalDate;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
/**
 * The official data of the society (F-003 design 3.1). {@code pan} and {@code gstin} are null for a caller without
 * {@code SOCIETY_VIEW_TAX} (AC-2.3). {@code profileComplete}: address line 1, city, state and PIN code are set.
 */
public record SocietyProfile(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        String registrationNo,
        LocalDate registrationDate,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String addressLine1,
        String addressLine2,
        String locality,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String city,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String stateCode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String pinCode,
        String email,
        String phone,
        String pan,
        String gstin,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) AreaBasis areaBasis,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean profileComplete,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version) {}
