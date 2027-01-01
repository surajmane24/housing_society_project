package com.hsp.statement.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

/** What the person saw in the confirmation; anything else is asked again. */
public record RecordRunRequest(@NotNull(message = "{validation.required}") Integer payments, @NotNull(message = "{validation.required}") BigDecimal total,
        @NotNull(message = "{validation.required}") @Pattern(regexp = "[0-9a-f]{64}", message = "{validation.invalid}") String stamp) {}
