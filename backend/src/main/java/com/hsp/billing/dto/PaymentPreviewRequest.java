package com.hsp.billing.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record PaymentPreviewRequest(
        @NotNull(message = "{validation.required}") UUID flatId,
        @NotNull(message = "{validation.required}") @Digits(integer = 7, fraction = 2, message = "{validation.money}")
        @DecimalMin(value = "0.01", message = "{validation.min}") @DecimalMax(value = "9999999.99", message = "{validation.max}") BigDecimal amount) {}
