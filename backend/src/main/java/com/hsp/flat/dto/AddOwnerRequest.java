package com.hsp.flat.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** POST /flats/{id}/owners (AC-5.1). {@code flatVersion} is the version of the flat the client saw (BR-18). */
public record AddOwnerRequest(@NotNull(message = "{validation.required}") @Valid PersonChoice person,
        @NotNull(message = "{validation.required}") LocalDate ownerSince, Boolean primary,
        @NotNull(message = "{validation.required}") Long flatVersion) {}
