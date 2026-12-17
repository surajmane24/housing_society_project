package com.hsp.flat.dto;

import com.hsp.flat.entity.Household;
import com.hsp.flat.entity.LinkRelation;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/**
 * One person of the "Link residents to flats" screen (design 3.6, AC-10.1, 10.3). {@code proposedFlat} is null when no flat or more than
 * one flat matches the old label ({@code matchCount} says which); the admin then chooses the flat by hand. {@code droppedRoles} are
 * the resident roles of F-002 that the single link does not keep (a person with Owner and Tenant on one label).
 */
public record Proposal(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID memberId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long memberVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String maskedMobile,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> roles,
        String legacyFlatLabel,
        ProposedFlat proposedFlat,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LinkRelation proposedRelation,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Household proposedHousehold,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int matchCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> droppedRoles) {

    public record ProposedFlat(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String label) {}
}
