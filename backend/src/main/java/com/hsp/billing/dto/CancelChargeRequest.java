package com.hsp.billing.dto;

import com.hsp.common.text.ReasonRules;
import com.hsp.common.text.ReasonText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** "Cancel whole charge" (F-006 AC-5.3): {@code confirmLiveBills} is the number of live bills the user saw and typed. */
public record CancelChargeRequest(
        @ReasonText @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = ReasonRules.MIN, maxLength = ReasonRules.MAX) String reason,
        @NotNull(message = "{validation.required}") Integer confirmLiveBills) {

    public CancelChargeRequest {
        reason = ReasonRules.clean(reason);
    }
}
