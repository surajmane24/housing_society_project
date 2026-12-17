package com.hsp.flat.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** What an import creates (preview) or created (result). Rows that exist already with the same values are "unchanged" and skipped (AC-11.5). */
public record ImportCounts(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) int newWings,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int newFlats,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int unchangedFlats,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int newPeople,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int linksToExistingPeople,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int newLinks,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int unchangedLinks) {}
