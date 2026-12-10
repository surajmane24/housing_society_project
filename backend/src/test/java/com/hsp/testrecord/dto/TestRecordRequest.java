package com.hsp.testrecord.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** {@code version} is required on update only (optimistic lock, Q6). */
public record TestRecordRequest(
        @NotBlank(message = "{validation.required}") @Size(max = 100, message = "{validation.size}") String name,
        @NotNull(message = "{validation.required}") @DecimalMin(value = "0.00", message = "{validation.min}")
                @Digits(integer = 10, fraction = 2, message = "{validation.digits}") BigDecimal amount,
        Long version) {}
