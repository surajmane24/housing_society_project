package com.hsp.billing.dto;

import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillStatus;
import com.hsp.billing.entity.ChargeCategory;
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

/**
 * Everything a bill shows, copied as it was on the bill date (BR-13). The same shape for the committee and for My bills (AC-13.3).
 * {@code lateFeeRule} is the rule copied onto the bill (null = no late fee); {@code lateFeeItems} is the breakdown of its "Late fee" line;
 * {@code earlierDuesAmount} is the sum of the rows of that breakdown this reader may not see one by one, "Earlier dues of the flat" (B-052, D-24); null when
 * there is none, so always null for the committee. The items and this sum add up to the "Late fee" line.
 * {@code lateFeesElsewhere} (committee only, never sent to residents) lists later bills that hold the late fee of this bill (AC-7.7).
 * A one-time bill (F-006) has {@code title}, {@code category} and {@code description} and no {@code billingMonth}; {@code oneTimeChargeId} is
 * for the committee only.
 */
public record BillDetails(UUID id, String billNumber, BillKind kind, @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12") YearMonth billingMonth,
        LocalDate billDate, LocalDate dueDate, UUID flatId, String flatLabel, FlatUse flatUse, BigDecimal area, AreaBasis areaBasis, List<String> billedTo,
        List<BillLineView> lines, BigDecimal total, String note, BillStatus status, String cancelReason, Instant cancelledAt, String cancelledByName,
        Letterhead society, Long version, BillSettlement settlement, LateFeeWaiverView lateFeeWaiver, LateFeeSettings lateFeeRule, List<LateFeeItemView> lateFeeItems,
        BigDecimal earlierDuesAmount, List<LateFeeElsewhere> lateFeesElsewhere, String title, ChargeCategory category, String description, UUID oneTimeChargeId) {}
