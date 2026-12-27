package com.hsp.account.dto;

import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.ValidEmail;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** The address I want and the code from its mailbox. The server keeps only a hash of the address between the two steps, so it is sent again. */
public record NewAddressCodeRequest(
        @NotBlank(message = "{validation.required}") @ValidEmail @Schema(format = "email") String email,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "123456")
        @NotNull(message = "{validation.required}") @Pattern(regexp = "^[0-9]{6}$", message = "{validation.invalid}") String code) {

    @Override
    public String toString() {
        return "NewAddressCodeRequest[" + EmailAddress.mask(email) + ", ***]";
    }
}
