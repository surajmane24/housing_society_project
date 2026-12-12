package com.hsp.people.dto;

import com.hsp.common.contact.ValidMobile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** A new number for a person (AC-6.6). */
public record ChangeMobileRequest(
        @NotBlank(message = "{validation.required}") @ValidMobile String mobile,
        @NotNull(message = "{validation.required}") Long version) {}
