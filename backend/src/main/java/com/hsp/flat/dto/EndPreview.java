package com.hsp.flat.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/** The answer of the end preview: the links that would end and the people who would lose access to HSP (BR-11). */
public record EndPreview(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<LinkView> endingLinks,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Person> losingAccess) {
    public record Person(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID memberId,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name) {}
}
