package com.hsp.people.dto;

import com.hsp.common.text.SafeText;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * My own profile change (AC-7.2, 7.5): name, email and language only. Any other field in the body (number, roles, flat
 * label, status, society) is ignored by Jackson and never read (AC-7.4).
 */
public record UpdateMeRequest(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 100, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @Size(max = 254, message = "{validation.size}") @Email(message = "{validation.invalid}") @SafeText String email,
        @NotBlank(message = "{validation.required}") @Pattern(regexp = "en|hi|mr", message = "{validation.invalid}") String language,
        @NotNull(message = "{validation.required}") Long version) {}
