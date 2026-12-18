package com.hsp.billing.dto;

import com.hsp.billing.entity.AppliesTo;
import com.hsp.billing.entity.ChargeMethod;
import java.util.UUID;

public record ChargeHeadListItem(UUID id, String name, ChargeMethod method, AppliesTo appliesTo, int displayOrder, boolean active,
        RateView currentRate, RateView nextRate, int selectedFlatCount, long version) {}
