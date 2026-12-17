package com.hsp.flat.dto;

import com.hsp.flat.entity.EndReason;
import com.hsp.flat.entity.FamilyRelation;
import com.hsp.flat.entity.Household;
import com.hsp.flat.entity.LinkRelation;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One person in one flat (design 3.3). {@code mobile} is null without the right to see full numbers. {@code movedInBefore} is the
 * creation date of a link made by the upgrade of F-002 people (no move-in date known): shown as "before <date>" (AC-10.2).
 */
public record LinkView(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID linkId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID memberId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String maskedMobile,
        String mobile,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LinkRelation relation,
        FamilyRelation familyRelation,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Household household,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean primary,
        LocalDate movedInOn,
        LocalDate movedInBefore,
        LocalDate movedOutOn,
        EndReason endReason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String memberStatus,
        String addedByName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant addedOn,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version) {}
