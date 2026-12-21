package com.hsp.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** N9: exactly six ASCII digits. */
public record EmailCodeRequest(@Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "123456") @NotNull @Pattern(regexp = "^[0-9]{6}$") String code) {

    /** The code is a secret: never in a log or a message. */
    @Override
    public String toString() {
        return "EmailCodeRequest[***]";
    }
}
