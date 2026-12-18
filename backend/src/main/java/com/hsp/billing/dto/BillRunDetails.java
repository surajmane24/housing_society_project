package com.hsp.billing.dto;

import com.hsp.billing.entity.BillRunStatus;
import com.hsp.billing.entity.BillRunTrigger;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

public record BillRunDetails(UUID id, @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12") YearMonth month,
        BillRunTrigger trigger, String startedByName, Instant startedAt, Instant finishedAt, BillRunStatus status, String failureCode,
        String failureFlatLabel, int billsMade, int flatsSkipped, int flatsAlreadyBilled, BigDecimal total, List<SkippedFlat> skipped) {}
