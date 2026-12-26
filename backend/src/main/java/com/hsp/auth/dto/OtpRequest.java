package com.hsp.auth.dto;

import com.hsp.common.contact.ValidMobile;
import jakarta.validation.constraints.NotBlank;

public record OtpRequest(@NotBlank(message = "{validation.required}") @ValidMobile String mobile) {

    /** Keeps the number out of any log line that prints the request by accident (F-025 AC-4.8). */
    @Override
    public String toString() {
        return "OtpRequest[]";
    }
}
