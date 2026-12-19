package com.hsp.billing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.YearMonth;

/** A new rate from a month on; {@code version} is the head's version. */
public record NewRateRequest(
        @NotNull(message = "{validation.required}") @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2027-01") YearMonth effectiveFrom,
        @Digits(integer = 7, fraction = 2, message = "{validation.money}") @DecimalMin(value = "0.01", message = "{validation.min}") BigDecimal residentialRate,
        @Digits(integer = 7, fraction = 2, message = "{validation.money}") @DecimalMin(value = "0.01", message = "{validation.min}") BigDecimal commercialRate,
        @Digits(integer = 7, fraction = 2, message = "{validation.money}") @DecimalMin(value = "0.01", message = "{validation.min}") BigDecimal unitRate,
        @NotNull(message = "{validation.required}") Long version) {

    public RateInput rate() {
        return new RateInput(residentialRate, commercialRate, unitRate);
    }
}
