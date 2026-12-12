package com.hsp.flat.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The answer of adding a family member as a resident: the flat as he sees it now, and whether a new person was created (invitation text to copy). */
public record MyFamilyResult(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) MyFlat flat,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean invited) {}
