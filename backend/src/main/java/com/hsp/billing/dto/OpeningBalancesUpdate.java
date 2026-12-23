package com.hsp.billing.dto;

import com.hsp.common.validation.NoNullElements;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Only the changed rows, at most 5,000 (F-005 E8). Both amounts empty = clear the flat's entry. The rows are checked by {@code RequestListGuard} (B-051). */
public record OpeningBalancesUpdate(LocalDate asOn, Long setupVersion,
        @NotNull(message = "{validation.required}") @Size(max = 5000, message = "{validation.size}") @NoNullElements List<OpeningBalanceInput> rows) {

    public record OpeningBalanceInput(
            @NotNull(message = "{validation.required}") UUID flatId,
            @Digits(integer = 7, fraction = 2, message = "{validation.money}") @DecimalMin(value = "0.01", message = "{validation.min}")
            @DecimalMax(value = "9999999.99", message = "{validation.max}") BigDecimal owes,
            @Digits(integer = 7, fraction = 2, message = "{validation.money}") @DecimalMin(value = "0.01", message = "{validation.min}")
            @DecimalMax(value = "9999999.99", message = "{validation.max}") BigDecimal advance,
            Long version) {}
}
