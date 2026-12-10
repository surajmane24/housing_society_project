package com.hsp.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The answer to "send me a code": the same for every valid number (BR-7). */
public record OtpResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String maskedMobile,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long expiresInSeconds,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long resendAfterSeconds) {}
