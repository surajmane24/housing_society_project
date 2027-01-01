package com.hsp.statement.dto;

import java.math.BigDecimal;
import java.util.List;

/** AC-3.1, AC-4.1. {@code alreadyKnown + newLines} is {@code moneyIn}. */
public record ReadCounts(int rowsRead, int moneyIn, BigDecimal moneyInSum, int moneyOut, BigDecimal moneyOutSum, List<SkippedRows> skipped, int alreadyKnown, int newLines) {}
