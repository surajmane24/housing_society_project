package com.hsp.common.spreadsheet;

/** A file that cannot be read as a template; {@code reason} is one of the stable reasons of the API (E-11). */
public class SpreadsheetException extends RuntimeException {

    public enum Reason { NOT_XLSX, ENCRYPTED, MISSING_SHEET, WRONG_COLUMNS, OLD_TEMPLATE, TOO_MANY_ROWS, UNREADABLE, TOO_LARGE, UNPACKED_TOO_LARGE }

    private final transient Reason reason;

    public SpreadsheetException(Reason reason, String logMessage) {
        super(logMessage);
        this.reason = reason;
    }

    public SpreadsheetException(Reason reason, String logMessage, Throwable cause) {
        super(logMessage, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
