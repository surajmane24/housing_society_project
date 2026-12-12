package com.hsp.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/**
 * The answer to "send me a code": the same for every valid number (BR-7). {@code codeRequestId} is a random id for
 * every valid number, known or not; the code belongs to it (SEC-12). It is not the {@code requestId} of an error.
 */
public record OtpResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID codeRequestId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String maskedMobile,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long expiresInSeconds,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long resendAfterSeconds) {

    /** The id belongs on the screen only, not in a log line. */
    @Override
    public String toString() {
        return "OtpResponse[masked]";
    }
}
