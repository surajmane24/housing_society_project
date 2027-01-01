package com.hsp.statement.dto;

import java.math.BigDecimal;

/** What pressing "Record" would do now (AC-7.1). {@code needReference}: lines that are ready but for a reference (AC-6.4). */
public record ReadyToRecord(int payments, BigDecimal total, int flats, int needReference) {}
