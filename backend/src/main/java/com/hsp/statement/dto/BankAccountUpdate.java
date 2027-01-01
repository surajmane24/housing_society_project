package com.hsp.statement.dto;

import com.hsp.common.text.SafeText;
import com.hsp.common.text.TextRules;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A changed bank account (E3) with the version the caller saw. An account that is not active is no longer offered for a new upload (AC-1.3). */
public record BankAccountUpdate(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 40, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @NotNull(message = "{validation.required}") @Pattern(regexp = BankAccountCreate.LAST4, message = "{validation.last4}") String last4,
        @NotNull(message = "{validation.required}") Boolean active,
        @NotNull(message = "{validation.required}") Long version) {

    public BankAccountUpdate {
        name = TextRules.strip(name);
    }
}
