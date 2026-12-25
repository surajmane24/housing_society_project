package com.hsp.notice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

/**
 * For the confirmation before publishing (AC-4.1, 4.6).
 *
 * @param recipients   the people who will get the message now: every reader but the caller (R-7)
 * @param urgentLeft   how many Urgent notices are possible now, 0 to 3
 * @param urgentNextAt when the next one is possible; absent while {@code urgentLeft} is more than 0
 */
public record NoticeAudience(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int recipients,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int urgentLeft,
        Instant urgentNextAt) {}
