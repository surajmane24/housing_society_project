package com.hsp.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/** N8: the code was sent (or is being sent) and is valid until this time. */
public record EmailCodeRequested(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant validUntil) {}
