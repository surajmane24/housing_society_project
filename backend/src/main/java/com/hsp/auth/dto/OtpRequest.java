package com.hsp.auth.dto;

import com.hsp.common.contact.ValidMobile;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record OtpRequest(
        @NotBlank(message = "{validation.required}") @ValidMobile String mobile,
        @Schema(description = "Phone only: the deviceMark of the last login on this phone. The web app has it in a cookie that scripts cannot read. An unknown one is ignored.") String deviceMark) {

    /** Keeps the number and the mark out of any log line that prints the request by accident (F-025 AC-4.8). */
    @Override
    public String toString() {
        return "OtpRequest[]";
    }
}
