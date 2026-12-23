package com.hsp.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** What issuing a one-time charge would do; nothing is saved (F-006 E2). {@code previewToken} is sent back with the issue request. */
public record ChargePreview(LocalDate chargeDate, LocalDate dueDate, int flatCount, BigDecimal total, String previewToken, List<ChargePreviewFlat> flats) {}
