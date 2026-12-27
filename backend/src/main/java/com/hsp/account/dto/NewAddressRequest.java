package com.hsp.account.dto;

import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.ValidEmail;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** The address I want; a code goes there. */
public record NewAddressRequest(@NotBlank(message = "{validation.required}") @ValidEmail @Schema(format = "email") String email) {

    @Override
    public String toString() {
        return "NewAddressRequest[" + EmailAddress.mask(email) + "]";
    }
}
