package com.hsp.flat.dto;

import com.hsp.common.text.SafeText;
import com.hsp.flat.entity.FlatType;
import com.hsp.flat.entity.FlatUse;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * A flat to create or change (F-003 design 3.3). The number is 1 to 10 characters, letters and digits with {@code /} or {@code -}
 * inside, never a space (E-19); the area is square feet with at most 2 decimals (AC-4.3). {@code version} is needed for a change.
 */
public record FlatRequest(
        @NotNull(message = "{validation.required}") UUID wingId,
        @NotBlank(message = "{validation.required}") @Pattern(regexp = "\\s*[A-Za-z0-9][A-Za-z0-9/-]{0,9}\\s*", message = "{validation.flatNumber}") String number,
        @NotNull(message = "{validation.required}") @Min(value = -3, message = "{validation.min}") @Max(value = 200, message = "{validation.max}") Integer floor,
        @NotNull(message = "{validation.required}") FlatType type,
        @NotNull(message = "{validation.required}") FlatUse use,
        @NotNull(message = "{validation.required}") @DecimalMin(value = "0", inclusive = false, message = "{validation.area}")
        @Digits(integer = 5, fraction = 2, message = "{validation.area}") BigDecimal area,
        @Size(max = 30, message = "{validation.size}") @SafeText String shareCertificateNo,
        @NotNull(message = "{validation.required}") Boolean ownerLivesHere,
        Long version) {}
