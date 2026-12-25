package com.hsp.flat.dto;

import com.hsp.common.validation.NoNullElements;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/** POST /flats/{id}/transfer (AC-5.6): the flat is sold on {@code date}; the new owners start on the same day. */
public record TransferRequest(@NotNull(message = "{validation.required}") LocalDate date,
        @NotEmpty(message = "{validation.required}") @Size(max = 10, message = "{validation.size}") @NoNullElements List<@Valid PersonChoice> newOwners,
        Integer primaryIndex, @NotNull(message = "{validation.required}") Long flatVersion) {}
