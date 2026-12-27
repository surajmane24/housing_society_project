package com.hsp.account.dto;

import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.ValidEmail;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** A Society Admin gives a person another address (F-025 US-9). {@code confirmed}: he agreed to the text that says what follows (AC-9.3). */
public record ChangePersonEmailRequest(
        @NotBlank(message = "{validation.required}") @ValidEmail @Schema(format = "email") String email,
        @NotNull(message = "{validation.required}") Long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @NotNull(message = "{validation.required}") @AssertTrue(message = "{validation.required}") Boolean confirmed) {

    @Override
    public String toString() {
        return "ChangePersonEmailRequest[" + EmailAddress.mask(email) + ", " + version + "]";
    }
}
