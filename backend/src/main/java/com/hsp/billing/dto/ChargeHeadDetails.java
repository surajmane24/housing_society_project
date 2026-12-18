package com.hsp.billing.dto;

import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.ChargeMethod;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

public record ChargeHeadDetails(UUID id, String name, String description, ChargeMethod method, AppliesTo appliesTo, int displayOrder, boolean active,
        boolean onBills, List<RateView> rates, RateView currentRate, RateView nextRate, int selectedFlatCount,
        @Schema(type = "string", pattern = "^[0-9]{4}-(0[1-9]|1[0-2])$", example = "2026-12") YearMonth firstOpenMonth, int activeHeadCount, long version) {}
