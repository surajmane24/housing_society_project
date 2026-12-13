package com.hsp.common.spreadsheet;

import java.time.LocalDate;

/**
 * What one cell holds, read without evaluating anything. {@code formula} is true for a formula cell and for an error cell: the
 * value is not read then. A numeric cell with a date format has {@code date}; any other number is {@code text} without exponent and
 * without {@code .0} (a mobile number typed as a number stays {@code 9876543210}).
 */
public record CellValue(String text, LocalDate date, boolean formula) {

    public static final CellValue BLANK = new CellValue(null, null, false);

    public boolean isBlank() {
        return !formula && date == null && (text == null || text.isBlank());
    }
}
