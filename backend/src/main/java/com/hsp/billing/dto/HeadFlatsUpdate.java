package com.hsp.billing.dto;

import com.hsp.common.validation.NoNullElements;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The whole list of selected flats of a head. A large list: its elements are checked by {@code RequestListGuard}, so no {@code @Valid} here (B-051). */
public record HeadFlatsUpdate(@NotNull(message = "{validation.required}") Long version,
        @NotNull(message = "{validation.required}") @Size(max = 5000, message = "{validation.size}") @NoNullElements List<HeadFlatInput> flats) {}
