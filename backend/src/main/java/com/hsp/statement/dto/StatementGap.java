package com.hsp.statement.dto;

import java.time.LocalDate;
import java.util.UUID;

/** AC-10.2: no statement of this bank account has a line from the first to the last of these days. */
public record StatementGap(UUID bankAccountId, LocalDate from, LocalDate to) {}
