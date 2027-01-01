package com.hsp.statement.dto;

import com.hsp.statement.reading.ReadRow;
import java.util.List;

/** AC-3.1: how many rows were left out for this reason, and the numbers of the first ten. */
public record SkippedRows(ReadRow.Problem reason, int rows, List<Integer> firstRowNumbers) {}
