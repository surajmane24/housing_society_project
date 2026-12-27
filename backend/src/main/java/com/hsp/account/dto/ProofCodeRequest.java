package com.hsp.account.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** The code from the current mailbox: exactly six ASCII digits. */
public record ProofCodeRequest(@Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "123456")
        @NotNull(message = "{validation.required}") @Pattern(regexp = "^[0-9]{6}$", message = "{validation.invalid}") String code) {

    /** The code is a secret: never in a log or a message. */
    @Override
    public String toString() {
        return "ProofCodeRequest[***]";
    }
}
