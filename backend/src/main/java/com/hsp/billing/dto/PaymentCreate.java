package com.hsp.billing.dto;

import com.hsp.billing.entity.PaymentMode;
import com.hsp.common.text.SafeText;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** A payment to record (F-005 design 3.2). Rules that depend on the mode are checked in {@code PaymentRules}. */
public record PaymentCreate(
        @NotNull(message = "{validation.required}") UUID flatId,
        @NotNull(message = "{validation.required}") @Digits(integer = 7, fraction = 2, message = "{validation.money}")
        @DecimalMin(value = "0.01", message = "{validation.min}") @DecimalMax(value = "9999999.99", message = "{validation.max}") BigDecimal amount,
        @NotNull(message = "{validation.required}") PaymentMode mode,
        @NotNull(message = "{validation.required}") LocalDate receivedOn,
        @Size(max = 60, message = "{validation.size}") String reference,
        @Size(max = 20, message = "{validation.size}") String chequeNumber,
        LocalDate chequeDate,
        @Size(max = 60, message = "{validation.size}") @SafeText String bankName,
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 100, message = "{validation.size}") @SafeText String receivedFrom,
        @Size(max = 200, message = "{validation.size}") @SafeText String remark,
        Boolean confirmDuplicateReference) {

    public boolean confirmed() {
        return Boolean.TRUE.equals(confirmDuplicateReference);
    }
}
