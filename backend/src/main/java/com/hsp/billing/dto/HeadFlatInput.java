package com.hsp.billing.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** One selected flat; {@code units} only for a Per unit head (1 to 99). */
public record HeadFlatInput(@NotNull(message = "{validation.required}") UUID flatId,
        @Min(value = 1, message = "{validation.min}") @Max(value = 99, message = "{validation.max}") Integer units) {}
