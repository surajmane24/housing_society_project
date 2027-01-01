package com.hsp.statement.dto;

import jakarta.validation.constraints.NotNull;

public record LineVersionRequest(@NotNull(message = "{validation.required}") Long version) {}
