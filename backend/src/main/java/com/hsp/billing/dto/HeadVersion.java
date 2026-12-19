package com.hsp.billing.dto;

import jakarta.validation.constraints.NotNull;

/** The version of the head the client holds (activate, deactivate). */
public record HeadVersion(@NotNull(message = "{validation.required}") Long version) {}
