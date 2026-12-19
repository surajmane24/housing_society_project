package com.hsp.billing.dto;

import com.hsp.billing.entity.ChargeMethod;
import java.util.List;

public record HeadFlatsView(long headVersion, ChargeMethod method, List<HeadFlatItem> flats) {}
