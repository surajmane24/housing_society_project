package com.hsp.people.dto;

import com.hsp.common.text.SafeText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The welcome step of an invited person (AC-5.6): check the name, choose the language, confirm. */
public record ActivationRequest(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 100, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @NotBlank(message = "{validation.required}") @Pattern(regexp = "en|hi|mr", message = "{validation.invalid}") String language,
        @NotNull(message = "{validation.required}") Long version) {}
