package com.hsp.auth.dto;

import com.hsp.common.contact.ValidMobile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record LoginRequest(
        @NotBlank(message = "{validation.required}") @ValidMobile String mobile,
        @NotBlank(message = "{validation.required}") @Pattern(regexp = "[0-9]{6}", message = "{validation.invalid}") String code,
        @NotNull(message = "{validation.required}") ClientType client) {

    /** Keeps the code out of any log line that prints the request by accident. */
    @Override
    public String toString() {
        return "LoginRequest[client=" + client + "]";
    }
}
