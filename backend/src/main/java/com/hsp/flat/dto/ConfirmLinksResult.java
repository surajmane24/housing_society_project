package com.hsp.flat.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** How many people were linked by a confirmation. */
public record ConfirmLinksResult(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) int linked) {}
