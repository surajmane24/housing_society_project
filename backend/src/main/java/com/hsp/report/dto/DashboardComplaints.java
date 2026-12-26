package com.hsp.report.dto;

import com.hsp.complaint.dto.ComplaintPeriodFigures.Closed;
import com.hsp.complaint.dto.HandlerComplaintFigures;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.YearMonth;

/**
 * The dashboard part "Complaints" (F-012 E3, F11 to F13). Numbers only: no name, flat, title, text or handler (AC-7.6).
 *
 * @param month of {@code raised} and {@code closed}
 * @param asOf  the moment of {@code now}, the numbers above "All complaints"
 */
public record DashboardComplaints(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) YearMonth month,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant asOf,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) HandlerComplaintFigures now,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long raised,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Closed closed) {}
