package com.hsp.statement.reading;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.spreadsheet.DelimitedTextReader;
import com.hsp.common.spreadsheet.Grid;
import com.hsp.common.spreadsheet.GridLimits;
import com.hsp.common.spreadsheet.SpreadsheetException;
import com.hsp.common.spreadsheet.SpreadsheetReader;
import java.nio.charset.StandardCharsets;

/**
 * An uploaded file as a table, by its content and never by its name; another file type later is one more reader here (D-2). Every refusal is
 * {@code STATEMENT_FILE_REFUSED} with a {@code reason} that says what to do (AC-2.6).
 */
public final class StatementFiles {

    public enum FileType { XLSX, CSV }

    /** The reasons of the API; each has its text {@code error.STATEMENT_FILE_REFUSED.<reason>} in three languages. */
    public enum Refusal { XLS, PDF, PICTURE, ENCRYPTED, EMPTY, TOO_LARGE, TOO_MANY_ROWS, TOO_MANY_COLUMNS, UNPACKED_TOO_LARGE, NOT_TEXT, UNREADABLE, NO_HEADINGS }

    public record StatementFile(FileType type, Grid grid) {}

    private StatementFiles() {}

    /** @param limits {@code maxRows} holds for the whole table: the rows down to the headings and those below */
    public static StatementFile read(byte[] data, GridLimits limits) {
        if (data == null || data.length == 0) {
            throw refused(Refusal.EMPTY);
        }
        if (data.length > limits.maxFileBytes()) {
            throw refused(Refusal.TOO_LARGE);
        }
        try {
            if (starts(data, "PK\u0003\u0004") || starts(data, "\u00d0\u00cf\u0011\u00e0")) {
                return new StatementFile(FileType.XLSX, SpreadsheetReader.readGrid(data, limits, StatementLayouts::hasHeadings));
            }
            if (starts(data, "%PDF")) {
                throw refused(Refusal.PDF);
            }
            if (starts(data, "\u00ff\u00d8\u00ff") || starts(data, "\u0089PNG") || starts(data, "GIF8") || starts(data, "RIFF") && at(data, 8, "WEBP")) {
                throw refused(Refusal.PICTURE);
            }
            return new StatementFile(FileType.CSV, DelimitedTextReader.read(data, limits));
        } catch (SpreadsheetException e) {
            throw refused(switch (e.reason()) {
                case ENCRYPTED -> Refusal.ENCRYPTED;
                case EMPTY -> Refusal.EMPTY;
                case TOO_LARGE -> Refusal.TOO_LARGE;
                case TOO_MANY_ROWS -> Refusal.TOO_MANY_ROWS;
                case TOO_MANY_COLUMNS -> Refusal.TOO_MANY_COLUMNS;
                case UNPACKED_TOO_LARGE -> Refusal.UNPACKED_TOO_LARGE;
                case NOT_TEXT -> Refusal.NOT_TEXT;
                case NOT_XLSX -> starts(data, "PK") ? Refusal.UNREADABLE : Refusal.XLS;
                case MISSING_SHEET, WRONG_COLUMNS, OLD_TEMPLATE, UNREADABLE -> Refusal.UNREADABLE;
            });
        }
    }

    public static HspException refused(Refusal reason) {
        return new HspException(ErrorCode.STATEMENT_FILE_REFUSED, "Statement file refused: " + reason).withDetail("error.STATEMENT_FILE_REFUSED." + reason).with("reason", reason.name());
    }

    private static boolean starts(byte[] data, String magic) {
        return at(data, 0, magic);
    }

    private static boolean at(byte[] data, int offset, String magic) {
        byte[] m = magic.getBytes(StandardCharsets.ISO_8859_1);
        if (data.length < offset + m.length) {
            return false;
        }
        for (int i = 0; i < m.length; i++) {
            if (data[offset + i] != m[i]) {
                return false;
            }
        }
        return true;
    }
}
