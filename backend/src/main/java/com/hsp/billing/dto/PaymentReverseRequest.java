package com.hsp.billing.dto;

import com.hsp.billing.entity.ReversalKind;
import com.hsp.common.text.SafeText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PaymentReverseRequest(
        @NotNull(message = "{validation.required}") ReversalKind kind,
        @NotBlank(message = "{validation.required}") @Size(min = 5, max = 200, message = "{validation.size}") @SafeText String reason,
        @NotNull(message = "{validation.required}") Long version) {}
