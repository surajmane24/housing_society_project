package com.hsp.flat.dto;

import com.hsp.common.contact.ValidMobile;
import com.hsp.common.text.SafeText;
import com.hsp.flat.entity.FamilyRelation;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** POST /my-flats/{flatId}/family: an Owner or Tenant adds a family member to the own household (AC-7.1). The move-in date is today when missing. */
public record MyFamilyRequest(
        @NotBlank(message = "{validation.required}") @Size(min = 2, max = 100, message = "{validation.size}") @SafeText(startsWithLetterOrDigit = true) String name,
        @NotBlank(message = "{validation.required}") @ValidMobile String mobile,
        @NotNull(message = "{validation.required}") FamilyRelation familyRelation, LocalDate movedInOn) {}
