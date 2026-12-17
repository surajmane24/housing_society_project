package com.hsp.flat.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** PUT /flats/{id}/links/{linkId}/dates (AC-8.2): correct the move-in and move-out dates of a link. */
public record LinkDatesRequest(@NotNull(message = "{validation.required}") LocalDate movedInOn, LocalDate movedOutOn,
        @NotNull(message = "{validation.required}") Long version) {}
