package com.hsp.statement.dto;

import com.hsp.common.text.SafeText;
import com.hsp.common.text.TextRules;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** A new bank account (E2): a short name and the last 4 digits, never the full number (AC-1.1). */
public record BankAccountCreate(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 40, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @NotNull(message = "{validation.required}") @Pattern(regexp = BankAccountCreate.LAST4, message = "{validation.last4}") String last4) {

    static final String LAST4 = "[0-9]{4}";

    public BankAccountCreate {
        name = TextRules.strip(name);
    }
}
