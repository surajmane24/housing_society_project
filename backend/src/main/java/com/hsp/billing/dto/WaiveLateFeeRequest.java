package com.hsp.billing.dto;

import com.hsp.common.text.SafeText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WaiveLateFeeRequest(@NotBlank(message = "{validation.required}") @Size(min = 5, max = 200, message = "{validation.size}") @SafeText String reason) {}
