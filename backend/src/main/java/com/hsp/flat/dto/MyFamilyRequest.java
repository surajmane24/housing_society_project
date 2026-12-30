package com.hsp.flat.dto;

import com.hsp.common.contact.ValidEmail;
import com.hsp.common.contact.ValidMobile;
import com.hsp.common.text.SafeText;
import com.hsp.flat.entity.FamilyRelation;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** POST /my-flats/{flatId}/family: an Owner or Tenant adds a family member to the own household (AC-7.1). The move-in date is today when missing. The login codes go to {@code email} (F-025). */
public record MyFamilyRequest(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 100, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @NotBlank(message = "{validation.required}") @ValidMobile String mobile,
        @NotBlank(message = "{validation.required}") @ValidEmail @Schema(format = "email") String email,
        @NotNull(message = "{validation.required}") FamilyRelation familyRelation, LocalDate movedInOn) {}
