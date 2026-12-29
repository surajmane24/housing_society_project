package com.hsp.billing.dto;

import com.hsp.common.text.ReasonRules;
import com.hsp.common.text.ReasonText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.YearMonth;

public record CancelMonthRequest(
        @NotNull(message = "{validation.required}") @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12") YearMonth month,
        @NotNull(message = "{validation.required}") @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12") YearMonth confirmMonth,
        @ReasonText @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = ReasonRules.MIN, maxLength = ReasonRules.MAX) String reason) {

    public CancelMonthRequest {
        reason = ReasonRules.clean(reason);
    }
}
