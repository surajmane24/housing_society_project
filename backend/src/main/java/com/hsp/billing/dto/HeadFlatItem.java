package com.hsp.billing.dto;

import java.util.UUID;

public record HeadFlatItem(UUID flatId, String label, UUID wingId, Integer units) {}
