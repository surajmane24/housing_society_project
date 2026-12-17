package com.hsp.flat.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The answer of an add: the new link, whether a new person was created (then "Copy invitation text" is offered), and the flat. */
public record LinkResult(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) LinkView link,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean invited,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FlatDetails flat) {}
