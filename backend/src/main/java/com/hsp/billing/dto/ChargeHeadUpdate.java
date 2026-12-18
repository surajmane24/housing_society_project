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

/** Change of a head. {@code rate} is needed only when the method changes (D-15). */
public record ChargeHeadUpdate(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 60, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @Size(max = 200, message = "{validation.size}") @SafeText String description,
        @NotNull(message = "{validation.required}") ChargeMethod method,
        @NotNull(message = "{validation.required}") AppliesTo appliesTo,
        @NotNull(message = "{validation.required}") @Min(value = 1, message = "{validation.min}") @Max(value = 99, message = "{validation.max}") Integer displayOrder,
        @Valid RateInput rate,
        @NotNull(message = "{validation.required}") Long version) {}
