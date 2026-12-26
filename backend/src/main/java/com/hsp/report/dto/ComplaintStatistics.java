package com.hsp.report.dto;

import com.hsp.common.time.ReportPeriod;
import com.hsp.complaint.dto.ComplaintPeriodFigures.CategoryCount;
import com.hsp.complaint.dto.ComplaintPeriodFigures.Closed;
import com.hsp.complaint.dto.ComplaintPeriodFigures.Ratings;
import com.hsp.complaint.dto.HandlerComplaintFigures;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/**
 * The report "Complaint statistics" of a month or a financial year (F-012 E6, F11 to F14). Numbers only: no name, flat, title, text or handler (AC-7.6).
 *
 * @param now        of the moment {@code madeAt}, not of the period
 * @param categories always every category, in the order of the enum
 * @param total      the sum of the rows above it
 */
public record ComplaintStatistics(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ReportPeriod period,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant madeAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) HandlerComplaintFigures now,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<CategoryCount> categories,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) RaisedTotal total,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Closed closed,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Ratings ratings) {

    @Schema(name = "ComplaintsRaisedTotal")
    public record RaisedTotal(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long raised,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long notClosed) {}
}
