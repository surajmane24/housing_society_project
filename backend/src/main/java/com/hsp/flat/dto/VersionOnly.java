package com.hsp.flat.dto;

import jakarta.validation.constraints.NotNull;

/** A request that carries only the version of what it changes (make primary). */
public record VersionOnly(@NotNull(message = "{validation.required}") Long version) {}
