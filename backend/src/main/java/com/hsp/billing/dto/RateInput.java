package com.hsp.billing.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import java.math.BigDecimal;

/** The rates of a head, one to three of them by method (design 3.3). Money is a JSON string with at most 2 decimals. */
public record RateInput(
        @Digits(integer = 7, fraction = 2, message = "{validation.money}") @DecimalMin(value = "0.01", message = "{validation.min}") BigDecimal residentialRate,
        @Digits(integer = 7, fraction = 2, message = "{validation.money}") @DecimalMin(value = "0.01", message = "{validation.min}") BigDecimal commercialRate,
        @Digits(integer = 7, fraction = 2, message = "{validation.money}") @DecimalMin(value = "0.01", message = "{validation.min}") BigDecimal unitRate) {}
