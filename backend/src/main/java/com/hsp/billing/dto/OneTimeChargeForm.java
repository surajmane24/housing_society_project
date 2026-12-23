package com.hsp.billing.dto;

import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.ChargeCategory;
import com.hsp.billing.entity.ChargeMethod;
import com.hsp.common.text.SafeText;
import com.hsp.common.validation.NoNullElements;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The form of a one-time charge (F-006 design 3.2), for the preview and inside the issue request. {@code rate} is the amount per flat, or the rate
 * per sq.ft. Lengths (after trimming), limits and flats are checked in {@code OneTimeChargeRules}. The charge date is never sent: it is today.
 */
public record OneTimeChargeForm(
        @NotBlank(message = "{validation.required}") @SafeText String title,
        @NotNull(message = "{validation.required}") ChargeCategory category,
        @SafeText String description,
        @NotNull(message = "{validation.required}") ChargeMethod method,
        @NotNull(message = "{validation.required}") BigDecimal rate,
        @NotNull(message = "{validation.required}") AppliesTo appliesTo,
        @Size(max = 5000, message = "{validation.size}") @NoNullElements List<UUID> flatIds,
        @NotNull(message = "{validation.required}") LocalDate dueDate) {}
