package com.hsp.billing.service;

import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.ChargeCategory;
import com.hsp.billing.entity.ChargeMethod;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** "Charge these flats this amount once" (F-006 C-1), already cleaned: trimmed texts, blank description = null, flat ids never null. */
public record ChargeCommand(String title, ChargeCategory category, String description, ChargeMethod method, BigDecimal rate, AppliesTo appliesTo, List<UUID> flatIds, LocalDate dueDate) {}
