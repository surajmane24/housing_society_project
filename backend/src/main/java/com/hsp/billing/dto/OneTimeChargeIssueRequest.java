package com.hsp.billing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Issue exactly what the preview showed (F-006 AC-2.6): the form and the token of its preview. */
public record OneTimeChargeIssueRequest(
        @NotNull(message = "{validation.required}") @Valid OneTimeChargeForm charge,
        @NotBlank(message = "{validation.required}") @Pattern(regexp = "^$|^[0-9a-f]{64}$", message = "{validation.invalid}") String previewToken) {}
