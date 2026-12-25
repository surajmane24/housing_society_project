package com.hsp.complaint.dto;

import com.hsp.complaint.entity.ClosedHow;
import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.ComplaintStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** One of "My complaints" (AC-4.1). The complete list of fields is pinned by {@code ResidentViewShapeTest}. */
public record ResidentComplaintListItem(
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
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant lastUpdateAt) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "ResidentComplaintListItem[" + id + "]";
    }
}
