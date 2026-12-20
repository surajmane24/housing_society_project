package com.hsp.billing.dto;

import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillStatus;
import com.hsp.flat.entity.FlatUse;
import com.hsp.society.dto.Letterhead;
import com.hsp.society.entity.AreaBasis;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/** Everything a bill shows, copied as it was on the bill date (BR-13). The same shape for the committee and for My bills (AC-13.3). */
public record BillDetails(UUID id, String billNumber, BillKind kind, @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12") YearMonth billingMonth,
        LocalDate billDate, LocalDate dueDate, UUID flatId, String flatLabel, FlatUse flatUse, BigDecimal area, AreaBasis areaBasis, List<String> billedTo,
        List<BillLineView> lines, BigDecimal total, String note, BillStatus status, String cancelReason, Instant cancelledAt, String cancelledByName,
        Letterhead society, Long version, BillSettlement settlement) {}
