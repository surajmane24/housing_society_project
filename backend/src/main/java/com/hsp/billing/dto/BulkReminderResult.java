package com.hsp.billing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;

/** F-010 E4 (AC-15.2): flats reminded, people reached, and every skipped flat with the reason. */
public record BulkReminderResult(int flatsReminded, int people, List<SkippedReminder> skipped) {

    public record SkippedReminder(UUID flatId, String flatLabel, @Schema(allowableValues = {"REMINDED_RECENTLY", "NOBODY"}) String reason) {}
}
