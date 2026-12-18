package com.hsp.billing.dto;

import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.ChargeMethod;
import com.hsp.common.text.SafeText;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A new charge head with its first rate (design 3.3). */
public record ChargeHeadCreate(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 60, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @Size(max = 200, message = "{validation.size}") @SafeText String description,
        @NotNull(message = "{validation.required}") ChargeMethod method,
        @NotNull(message = "{validation.required}") AppliesTo appliesTo,
        @NotNull(message = "{validation.required}") @Min(value = 1, message = "{validation.min}") @Max(value = 99, message = "{validation.max}") Integer displayOrder,
        @NotNull(message = "{validation.required}") @Valid RateInput rate) {}
