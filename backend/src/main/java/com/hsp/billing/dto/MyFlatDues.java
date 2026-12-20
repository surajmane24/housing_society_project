package com.hsp.billing.dto;

import com.hsp.flat.entity.LinkRelation;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * What one of my flats owes (F-005 US-15). An owner sees total dues, overdue, advance, the opening dues still outstanding and every open
 * due; a tenant only the outstanding sum of the bills he may see, so {@code advance} and {@code openingDues} are null for him (Q13).
 */
public record MyFlatDues(UUID flatId, String flatLabel, LinkRelation relation, BigDecimal totalDues, BigDecimal overdueAmount, BigDecimal advance, BigDecimal openingDues,
        List<OpenDue> dues) {}
