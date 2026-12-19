package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record PreviewHead(UUID headId, String name, int lines, BigDecimal total) {}
