package com.hsp.flat.dto;

import com.hsp.flat.entity.FamilyRelation;
import com.hsp.flat.entity.Household;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** POST /flats/{id}/family by an admin (AC-7.8): a family member in the owner or the tenant household. */
public record FamilyAddRequest(@NotNull(message = "{validation.required}") Household household,
        @NotNull(message = "{validation.required}") @Valid PersonChoice person,
        @NotNull(message = "{validation.required}") FamilyRelation familyRelation, LocalDate movedInOn) {}
