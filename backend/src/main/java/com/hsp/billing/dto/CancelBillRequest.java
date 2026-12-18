package com.hsp.billing.dto;

import com.hsp.common.text.SafeText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CancelBillRequest(
        @NotBlank(message = "{validation.required}") @Size(min = 5, max = 200, message = "{validation.size}") @SafeText String reason,
        @NotNull(message = "{validation.required}") Long version) {}
