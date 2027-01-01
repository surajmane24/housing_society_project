package com.hsp.statement.dto;

import java.math.BigDecimal;

/**
 * What pressing "Record" would do now (AC-7.2).
 *
 * @param stamp stands for exactly these lines, flats and amounts; sent back with the press
 */
public record RecordSummary(int payments, int lines, BigDecimal total, int flats, String stamp) {}
