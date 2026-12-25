package com.hsp.complaint.dto;

import com.hsp.complaint.entity.ClosedHow;
import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.ComplaintStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** One of "All complaints" (AC-6.1). {@code wasAssignedTo}: the assignee is no handler any more, so the complaint counts as unassigned (AC-7.5). */
public record HandlerComplaintListItem(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long number,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ComplaintCategory category,
        String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ComplaintAbout about,
        String flatLabel,
        String place,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ComplaintStatus status,
        ClosedHow closedHow,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant raisedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant lastUpdateAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) HandlerPerson raisedBy,
        HandlerPerson assignee,
        String wasAssignedTo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant solveBy,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean pastTarget,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int commentCount,
        Integer ratingStars) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "HandlerComplaintListItem[" + id + "]";
    }
}
