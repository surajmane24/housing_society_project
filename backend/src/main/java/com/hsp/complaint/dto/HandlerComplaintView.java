package com.hsp.complaint.dto;

import com.hsp.complaint.entity.ClosedHow;
import com.hsp.complaint.entity.ComplaintAbout;
import com.hsp.complaint.entity.ComplaintCategory;
import com.hsp.complaint.entity.ComplaintStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The handler view of one complaint (AC-6.5). {@code answerMet} is absent while the time still runs; {@code raiserActions} only when the caller raised it himself.
 * {@code stateVersion} goes back with the steps of a handler, {@code statusVersion} with those of the raiser (design 0.7). */
public record HandlerComplaintView(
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
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long stateVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long statusVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int reopenedTimes,
        Instant confirmUntil,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ResidentPhoto> photos,
        ResidentRating rating,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) HandlerRaiser raiser,
        HandlerPerson assignee,
        String wasAssignedTo,
        HandlerPerson assignedBy,
        Instant assignedAt,
        String workGivenTo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant answerBy,
        Instant firstAnswerAt,
        Boolean answerMet,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant solveBy,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean pastTarget,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean isRaiser,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int commentCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int noteCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<HandlerEntry> timeline,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) HandlerActions actions,
        ResidentActions raiserActions) {

    /** No text, name or place: this may end up in a log (design 5.6). */
    @Override
    public String toString() {
        return "HandlerComplaintView[" + id + "]";
    }
}
