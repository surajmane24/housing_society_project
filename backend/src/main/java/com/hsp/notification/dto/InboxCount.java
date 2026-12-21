package com.hsp.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** N2 (exact number of unread items; the screens show "99+") and N5 (items marked read). */
public record InboxCount(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) long count) {}
