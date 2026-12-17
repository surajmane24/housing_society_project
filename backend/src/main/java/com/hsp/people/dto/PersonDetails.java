package com.hsp.people.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One person of the society (design 3.3). {@code mobile} is the full number and is null for a caller without
 * {@code PEOPLE_VIEW_MOBILE}. The email is not shown to others (design section 0). {@code version} is the version of
 * the membership, to be sent back with every change.
 */
public record PersonDetails(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String maskedMobile,
        String mobile,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> flatLabels,
        String legacyFlatLabel,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Residence> residences,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> roles,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"INVITED", "INVITE_EXPIRED", "ACTIVE", "DEACTIVATED"}) String status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant invitedAt,
        String invitedByName,
        Instant inviteValidUntil,
        Instant firstLoginAt,
        Instant lastLoginAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean self,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version) {}
