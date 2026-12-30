package com.hsp.billing.dto;

import com.hsp.billing.entity.ReversalKind;
import com.hsp.common.text.ReasonRules;
import com.hsp.common.text.ReasonText;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record PaymentReverseRequest(
        @NotNull(message = "{validation.required}") ReversalKind kind,
        @ReasonText @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = ReasonRules.MIN, maxLength = ReasonRules.MAX) String reason,
        @NotNull(message = "{validation.required}") Long version) {

    public PaymentReverseRequest {
        reason = ReasonRules.clean(reason);
    }
}
