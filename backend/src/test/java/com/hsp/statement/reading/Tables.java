package com.hsp.statement.reading;

import com.hsp.common.spreadsheet.Grid;
import com.hsp.common.spreadsheet.GridLimits;
import java.nio.charset.StandardCharsets;

/** Small tables for the tests of this package; {@code |} divides the cells. */
final class Tables {

    static final GridLimits LIMITS = new GridLimits(5 * 1024 * 1024, 5040, 40, 2000, 3 * 1024 * 1024, 4 * 1024 * 1024);

    private Tables() {}

    static Grid grid(String... rows) {
        return StatementFiles.read(String.join("\n", rows).getBytes(StandardCharsets.UTF_8), LIMITS).grid();
    }

    /** With the columns HSP proposes, for a bank account that ends in 4321. */
    static ReadStatement read(String... rows) {
        Grid grid = grid(rows);
        return StatementRows.read(grid.rows(), StatementLayouts.find(grid.rows(), null).layout(), 5000, "4321");
    }
}
