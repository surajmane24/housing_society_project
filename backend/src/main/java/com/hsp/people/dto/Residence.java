package com.hsp.people.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One flat of a person, current or past (AC-8.4): where he lives or lived and in which relation. {@code movedInBefore} is the
 * date a link of the upgrade (US-10) was made, when no move-in date is known.
 */
public record Residence(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID flatId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String label,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"OWNER", "TENANT", "FAMILY"}) String relation,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"OWNER", "TENANT"}) String household,
        LocalDate movedInOn, LocalDate movedInBefore, LocalDate movedOutOn,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean current) {}
