package com.hsp.society.dto;

import com.hsp.common.contact.ValidIndianPhone;
import com.hsp.common.contact.ValidEmail;
import com.hsp.common.text.SafeText;
import com.hsp.society.entity.AreaBasis;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * The society form (F-003 design 3.1, AC-2.2). Empty texts are stored as nothing. The state code, the phone and the date
 * rules that need the clock are checked in {@code SocietyProfileService}.
 */
public record SocietyProfileUpdate(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 150, message = "{validation.size}")
        @SafeText(startsWithLetterOrDigit = true) String name,
        @Size(max = 50, message = "{validation.size}") @SafeText String registrationNo,
        LocalDate registrationDate,
        @NotBlank(message = "{validation.required}") @Size(max = 150, message = "{validation.size}")
        @SafeText(startsWithLetterOrDigit = true) String addressLine1,
        @Size(max = 150, message = "{validation.size}") @SafeText String addressLine2,
        @Size(max = 150, message = "{validation.size}") @SafeText String locality,
        @NotBlank(message = "{validation.required}") @Size(max = 80, message = "{validation.size}")
        @SafeText(startsWithLetterOrDigit = true) String city,
        @NotBlank(message = "{validation.required}") String stateCode,
        @NotBlank(message = "{validation.required}") @Pattern(regexp = "[1-9][0-9]{5}", message = "{validation.pin}") String pinCode,
        @Size(max = 254, message = "{validation.size}") @ValidEmail @Schema(format = "email") String email,
        @ValidIndianPhone String phone,
        @Pattern(regexp = "|[A-Za-z]{5}[0-9]{4}[A-Za-z]", message = "{validation.pan}") String pan,
        @Pattern(regexp = "|[0-9]{2}[A-Za-z]{5}[0-9]{4}[A-Za-z][1-9A-Za-z][Zz][0-9A-Za-z]", message = "{validation.gstin}") String gstin,
        @NotNull(message = "{validation.required}") AreaBasis areaBasis,
        @NotNull(message = "{validation.required}") Long version) {}
