package com.hsp.billing.dto;

import com.hsp.common.text.SafeText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.YearMonth;

public record CancelMonthRequest(
        @NotNull(message = "{validation.required}") @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12") YearMonth month,
        @NotNull(message = "{validation.required}") @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12") YearMonth confirmMonth,
        @NotBlank(message = "{validation.required}") @Size(min = 5, max = 200, message = "{validation.size}") @SafeText String reason) {}
