package com.hsp.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** N9: the answer to a right code. */
public record EmailConfirmed(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean emailConfirmed) {}
