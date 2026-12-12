package com.hsp.people.dto;

import jakarta.validation.constraints.NotNull;

/** The body of a state change (deactivate, reactivate, renew, cancel): only the version the caller saw (AC-6.7). */
public record VersionRequest(@NotNull(message = "{validation.required}") Long version) {}
