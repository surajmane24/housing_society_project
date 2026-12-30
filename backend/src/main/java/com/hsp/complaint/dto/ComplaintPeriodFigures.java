package com.hsp.complaint.dto;

import com.hsp.complaint.entity.ComplaintCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Counts of a period (F-012 F12 to F14). Numbers and categories only: no name, flat, title, text or handler (AC-7.6). */
public final class ComplaintPeriodFigures {

    private ComplaintPeriodFigures() {}

    /**
     * Raised in the period, whatever became of them.
     *
     * @param notClosed  of these, not closed today
     * @param categories always every category, in the order of the enum; a complaint counts in the category it has now
     */
    public record Raised(long total, long notClosed, List<CategoryCount> categories) {}

    @Schema(name = "ComplaintCategoryCount")
    public record CategoryCount(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ComplaintCategory category,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long raised,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long notClosed) {}

    /** Closed in the period, and how: confirmed by the resident, automatically, withdrawn by the resident. */
    @Schema(name = "ComplaintsClosed")
    public record Closed(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long total,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long confirmed,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long auto,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long withdrawn) {}

    /**
     * Ratings given in the period.
     *
     * @param average one decimal place, half up; null without a rating
     */
    @Schema(name = "ComplaintRatings")
    public record Ratings(Double average, @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long count) {}
}
