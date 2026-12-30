package com.hsp.auth.dto;

import com.hsp.common.contact.ValidMobile;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;

public record LoginRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull(message = "{validation.required}") UUID codeRequestId,
        @NotBlank(message = "{validation.required}") @ValidMobile String mobile,
        @NotBlank(message = "{validation.required}") @Pattern(regexp = "[0-9]{6}", message = "{validation.invalid}") String code,
        @NotNull(message = "{validation.required}") ClientType client,
        @Schema(maxLength = 219, description = "MOBILE only: the deviceMark this phone has, sent back as it is, so that the phone stays known for the other people who logged in on it. Ignored on WEB, which has a cookie. An unknown, damaged or longer one is ignored, never refused.") String deviceMark) {

    /** Keeps the code, the request id and the mark out of any log line that prints the request by accident. */
    @Override
    public String toString() {
        return "LoginRequest[client=" + client + "]";
    }
}
