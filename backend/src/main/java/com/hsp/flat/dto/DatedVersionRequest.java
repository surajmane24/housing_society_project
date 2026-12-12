package com.hsp.flat.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** A date and the version the client saw: end a link, move out of a tenancy. */
public record DatedVersionRequest(@NotNull(message = "{validation.required}") LocalDate date,
        @NotNull(message = "{validation.required}") Long version) {}
