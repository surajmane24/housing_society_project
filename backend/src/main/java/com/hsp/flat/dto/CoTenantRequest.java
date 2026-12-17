package com.hsp.flat.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** POST /flats/{id}/tenancy/{tenancyId}/tenants (AC-6.2): one more tenant joins the current tenancy. {@code version} is the tenancy's. */
public record CoTenantRequest(@NotNull(message = "{validation.required}") @Valid PersonChoice person,
        @NotNull(message = "{validation.required}") LocalDate movedInOn, @NotNull(message = "{validation.required}") Long version) {}
