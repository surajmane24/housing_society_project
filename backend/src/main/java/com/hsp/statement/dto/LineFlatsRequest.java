package com.hsp.statement.dto;

import com.hsp.common.validation.NoNullElements;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** The flats a person chose for a line (AC-6.2, AC-6.3): one is a choice, 2 to 10 are a split. The amounts add up to what is open of the line. */
public record LineFlatsRequest(@NotNull(message = "{validation.required}") Long version,
        @NotNull(message = "{validation.required}") @Size(min = 1, max = 10, message = "{validation.size}") @NoNullElements List<@Valid FlatShare> parts) {

    /** The limits of one payment (F-005). */
    public record FlatShare(@NotNull(message = "{validation.required}") UUID flatId,
            @NotNull(message = "{validation.required}") @Digits(integer = 7, fraction = 2, message = "{validation.money}") @DecimalMin(value = "0.01", message = "{validation.min}")
            @DecimalMax(value = "9999999.99", message = "{validation.max}") BigDecimal amount) {}
}
