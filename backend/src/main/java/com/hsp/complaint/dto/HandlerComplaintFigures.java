package com.hsp.complaint.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The numbers above the list (AC-6.4); each is what the filter of the same name finds.
 *
 * @param resolved      waiting for the answer of the resident
 * @param pastTarget    Open or In progress and past "Solve by"
 * @param unassigned    not closed and without somebody who handles complaints now
 * @param ratingAverage of the last 90 days, one decimal place; null without a rating
 * @param ratingCount   of the last 90 days
 */
public record HandlerComplaintFigures(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long open,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long inProgress,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long resolved,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long pastTarget,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long unassigned,
        Double ratingAverage,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long ratingCount) {}
