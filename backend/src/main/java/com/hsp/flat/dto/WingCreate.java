package com.hsp.flat.dto;

import com.hsp.common.text.SafeText;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** New wing: a code of 1 to 10 letters or digits, unique ignoring case, and an optional name (F-003 AC-3.1, AC-3.2). */
public record WingCreate(
        @NotBlank(message = "{validation.required}") @Pattern(regexp = "\\s*[A-Za-z0-9]{1,10}\\s*", message = "{validation.wingCode}") String code,
        @Size(max = 50, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name) {}
