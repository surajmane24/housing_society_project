package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record PreviewFlat(UUID flatId, String label, List<String> billedTo, BigDecimal total, List<PreviewLine> lines) {}
