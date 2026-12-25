package com.hsp.complaint.dto;

import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.EntryAudience;
import com.hsp.complaint.entity.EntryKind;
import com.hsp.complaint.entity.RemovedKind;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One thing that happened, with the names. {@code actor} is absent when HSP did it. */
public record HandlerEntry(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) EntryKind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) EntryAudience audience,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant at,
        HandlerPerson actor,
        String text,
        Instant textRemovedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int round,
        ComplaintCategory oldCategory,
        ComplaintCategory newCategory,
        HandlerPerson assignee,
        Instant solveBy,
        Boolean targetMet,
        RemovedKind removedKind,
        UUID refEntryId,
        String reason,
        Integer removedCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ResidentPhoto> photos) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "HandlerEntry[" + id + "]";
    }
}
