package com.hsp.flat.dto;

import com.hsp.common.validation.NoNullElements;
import com.hsp.flat.entity.PoliceVerification;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/** POST /flats/{id}/tenancy (AC-6.1): tenants move in, one of them primary. */
public record TenancyRequest(@NotEmpty(message = "{validation.required}") @Size(max = 10, message = "{validation.size}") @NoNullElements List<@Valid PersonChoice> tenants,
        Integer primaryIndex, @NotNull(message = "{validation.required}") LocalDate movedInOn, LocalDate agreementStart, LocalDate agreementEnd,
        PoliceVerification policeVerification, LocalDate policeVerifiedOn, @NotNull(message = "{validation.required}") Long flatVersion) {}
