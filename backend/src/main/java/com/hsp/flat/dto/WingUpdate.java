package com.hsp.flat.dto;

import com.hsp.common.text.SafeText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Change of a wing: the version the caller saw (BR-18). A new code changes the label of every flat of the wing (AC-3.3). */
public record WingUpdate(
        @NotBlank(message = "{validation.required}") @Pattern(regexp = "\\s*[A-Za-z0-9]{1,10}\\s*", message = "{validation.wingCode}") String code,
        @Size(max = 50, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @NotNull(message = "{validation.required}") Long version) {}
