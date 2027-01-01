package com.hsp.statement.dto;

import java.time.LocalDate;
import java.util.UUID;

/** AC-7.7: the line a payment was recorded from. No text of the bank. */
public record PaymentOrigin(UUID statementId, UUID lineId, String bankAccountName, String last4, LocalDate date) {}
