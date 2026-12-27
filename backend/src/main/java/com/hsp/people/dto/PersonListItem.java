package com.hsp.people.dto;

import com.hsp.people.entity.EmailState;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One row of the people list (design 3.3). {@code id} is the member id. The number is always masked here. {@code flatLabels} are the
 * current flats, ordered by label; {@code legacyFlatLabel} is the free text of F-002, shown only while the person is not linked (AC-10.3).
 */
public record PersonListItem(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String maskedMobile,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> flatLabels,
        String legacyFlatLabel,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> roles,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"INVITED", "INVITE_EXPIRED", "ACTIVE", "DEACTIVATED"}) String status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant invitedAt,
        String invitedByName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) EmailState emailState) {}
