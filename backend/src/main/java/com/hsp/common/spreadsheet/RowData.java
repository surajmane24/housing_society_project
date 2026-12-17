package com.hsp.common.spreadsheet;

import java.util.List;

/** One data row: its row number as the user sees it in Excel (the header is row 1) and the cells in the order of the headers. */
public record RowData(int rowNumber, List<CellValue> cells) {

    public CellValue cell(int index) {
        return index < cells.size() ? cells.get(index) : CellValue.BLANK;
    }
}
