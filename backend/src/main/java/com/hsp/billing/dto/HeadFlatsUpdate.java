package com.hsp.billing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The whole list of selected flats of a head. */
public record HeadFlatsUpdate(@NotNull(message = "{validation.required}") Long version,
        @NotNull(message = "{validation.required}") @Size(max = 5000, message = "{validation.size}") List<@Valid @NotNull(message = "{validation.required}") HeadFlatInput> flats) {}
