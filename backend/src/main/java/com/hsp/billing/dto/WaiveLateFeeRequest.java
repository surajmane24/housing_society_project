package com.hsp.billing.dto;

import com.hsp.common.text.ReasonRules;
import com.hsp.common.text.ReasonText;
import io.swagger.v3.oas.annotations.media.Schema;

public record WaiveLateFeeRequest(@ReasonText @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = ReasonRules.MIN, maxLength = ReasonRules.MAX) String reason) {

    public WaiveLateFeeRequest {
        reason = ReasonRules.clean(reason);
    }
}
