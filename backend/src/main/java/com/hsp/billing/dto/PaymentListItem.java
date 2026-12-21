package com.hsp.billing.dto;

import com.hsp.billing.entity.PaymentMode;
import com.hsp.billing.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record PaymentListItem(UUID id, String receiptNumber, LocalDate receivedOn, UUID flatId, String flatLabel, BigDecimal amount, PaymentMode mode,
        String reference, String receivedFrom, PaymentStatus status) {}
