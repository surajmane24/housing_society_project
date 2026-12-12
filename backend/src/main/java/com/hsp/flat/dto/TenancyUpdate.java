package com.hsp.flat.dto;

import com.hsp.flat.entity.PoliceVerification;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** PUT /flats/{id}/tenancy/{tenancyId} (AC-6.4): agreement dates and police verification. */
public record TenancyUpdate(LocalDate agreementStart, LocalDate agreementEnd,
        @NotNull(message = "{validation.required}") PoliceVerification policeVerification, LocalDate policeVerifiedOn,
        @NotNull(message = "{validation.required}") Long version) {}
