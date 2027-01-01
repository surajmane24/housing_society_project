package com.hsp.statement.service;

import com.hsp.common.spreadsheet.GridLimits;
import com.hsp.common.spreadsheet.SpreadsheetReader;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code hsp.statements.*}, all figures in {@code application.yml}; {@code StartupSettingsGuard} checks their ranges (F-012.1 design 9).
 *
 * @param maxRows below the heading row
 * @param maxCellChars characters of one cell; one more refuses the file
 * @param xlsxMaxPartBytes real unpacked size of one part of an {@code .xlsx}, {@code xlsxMaxTotalBytes} of all
 * @param readsAtATime files on this server at the same moment; the next one waits {@code readWait}, then 429
 * @param recordStep lines in one step of a record run
 * @param recordPause between two lines, without the billing lock: when somebody of the society waits, and after every {@code recordPauseEvery} lines
 */
@ConfigurationProperties("hsp.statements")
public record StatementProperties(int maxFileBytes, int maxRows, int maxColumns, int maxCellChars, int xlsxMaxPartBytes, int xlsxMaxTotalBytes, int readsAtATime, Duration readWait,
        int recordStep, Duration recordPause, int recordPauseEvery) {

    public StatementProperties {
        if (maxFileBytes < 1 || maxRows < 1 || maxColumns < 1 || maxCellChars < 1 || xlsxMaxPartBytes < 1 || xlsxMaxTotalBytes < 1 || readsAtATime < 1 || readWait == null || recordStep < 1
                || recordPause == null || recordPauseEvery < 1) {
            throw new IllegalStateException("hsp.statements: every figure must be set");
        }
    }

    /** For {@code StatementFiles.read}: the rows down to the headings come on top of {@code maxRows}, which {@code StatementRows.read} checks. */
    public GridLimits gridLimits() {
        return new GridLimits(maxFileBytes, maxRows + SpreadsheetReader.TOP_ROWS, maxColumns, maxCellChars, xlsxMaxPartBytes, xlsxMaxTotalBytes);
    }
}
