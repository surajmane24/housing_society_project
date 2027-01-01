package com.hsp.common.spreadsheet;

import java.util.List;

/**
 * A table of somebody else as cells: no headings, no meaning (F-012.1 D-2). Rows without anything are left out, so look at {@link RowData#rowNumber()}; empty cells at the
 * end of a row are left out too.
 *
 * @param otherSheets the file has more visible sheets with something on them, which were not read
 */
public record Grid(List<RowData> rows, boolean otherSheets) {

    /** Without the cells, so that none of them reaches a log. */
    @Override
    public String toString() {
        return "Grid[" + rows.size() + " rows]";
    }

    /** Adds the cell at {@code column}, with blanks for what was skipped. */
    static void put(List<CellValue> cells, int column, CellValue value, GridLimits limits) {
        if (column >= limits.maxColumns()) {
            throw new SpreadsheetException(SpreadsheetException.Reason.TOO_MANY_COLUMNS, "more than " + limits.maxColumns() + " columns");
        }
        if (value.text() != null && value.text().length() > limits.maxCellChars()) {
            throw new SpreadsheetException(SpreadsheetException.Reason.UNREADABLE, "a cell with more than " + limits.maxCellChars() + " characters");
        }
        while (cells.size() < column) {
            cells.add(CellValue.BLANK);
        }
        cells.add(value);
    }

    static void checkRow(int rowNumber, GridLimits limits) {
        if (rowNumber > limits.maxRows()) {
            throw new SpreadsheetException(SpreadsheetException.Reason.TOO_MANY_ROWS, "more than " + limits.maxRows() + " rows");
        }
    }
}
