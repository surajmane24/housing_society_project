package com.hsp.notice.dto;

import com.hsp.common.text.ReasonRules;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/** Withdraw the notice in the version the person saw. The reason has 5 to 200 characters without the spaces at its ends ({@code ReasonRules.require}). */
public record NoticeWithdrawRequest(
        @NotNull(message = "{validation.required}") Long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = ReasonRules.MIN, maxLength = ReasonRules.MAX) String reason) {

    /** Not the reason: this may end up in a log (design 5.4). */
    @Override
    public String toString() {
        return "NoticeWithdrawRequest[version " + version + "]";
    }
}
