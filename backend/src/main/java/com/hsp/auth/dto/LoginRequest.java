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
        @NotNull(message = "{validation.required}") ClientType client) {

    /** Keeps the code and the request id out of any log line that prints the request by accident. */
    @Override
    public String toString() {
        return "LoginRequest[client=" + client + "]";
    }
}
