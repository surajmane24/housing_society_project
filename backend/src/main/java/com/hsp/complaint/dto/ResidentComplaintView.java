package com.hsp.complaint.dto;

import com.hsp.complaint.entity.ClosedHow;
import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.ComplaintStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The resident view of one complaint (AC-4.3). {@code statusVersion} goes back with a step of the raiser (design 0.7). What it must never hold: AC-4.4. Texts are plain text; the apps show them as text nodes. The complete list of fields is pinned by {@code ResidentViewShapeTest}. */
public record ResidentComplaintView(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long number,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ComplaintCategory category,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ComplaintAbout about,
        UUID flatId,
        String flatLabel,
        String place,
        Instant placeRemovedAt,
        String title,
        Instant titleRemovedAt,
        String description,
        Instant descriptionRemovedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ComplaintStatus status,
        ClosedHow closedHow,
        Instant closedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant raisedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant lastUpdateAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long statusVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int reopenedTimes,
        Instant confirmUntil,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ResidentPhoto> photos,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ResidentEntry> timeline,
        ResidentRating rating,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ResidentActions actions) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ResidentComplaintView[" + id + "]";
    }
}
