package com.hsp.billing.dto;

import com.hsp.common.text.SafeText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** "Cancel whole charge" (F-006 AC-5.3): {@code confirmLiveBills} is the number of live bills the user saw and typed. */
public record CancelChargeRequest(
        @NotBlank(message = "{validation.required}") @Size(min = 5, max = 200, message = "{validation.size}") @SafeText String reason,
        @NotNull(message = "{validation.required}") Integer confirmLiveBills) {}
