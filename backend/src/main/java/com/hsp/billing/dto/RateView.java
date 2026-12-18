package com.hsp.billing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;

public record RateView(UUID id, @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2027-01") YearMonth effectiveFrom,
        BigDecimal residentialRate, BigDecimal commercialRate, BigDecimal unitRate, boolean removable) {}
