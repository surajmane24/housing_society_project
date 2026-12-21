package com.hsp.billing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** What a run would do for a month; nothing is saved (design 3.4). {@code grandTotal} includes the late fees. */
public record BillPreview(
        @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12") YearMonth month,
        LocalDate billDate, LocalDate dueDate, int flatsToBill, int flatsSkipped, int flatsAlreadyBilled, BigDecimal grandTotal,
        List<PreviewHead> heads, List<SkippedFlat> skipped, List<RunProblem> problems, List<PreviewFlat> flats, int lateFeeFlats, BigDecimal lateFeeTotal) {}
