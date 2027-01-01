package com.hsp.common.limit;

/**
 * The kinds of requests with a limit (B-004, design 5.2). A new kind: a value here, its figures under {@code hsp.limits.<name>}, and its action with the
 * {@code _NOTED} names in the list of {@code action_attempt} (a migration, at most 24 characters each).
 */
public enum LimitedRequest {

    FLAT_IMPORT_PREVIEW("flat-import-preview", "IMPORT_PREVIEW"),
    FLAT_IMPORT("flat-import", "IMPORT_RUN"),
    FLAT_IMPORT_ERROR_FILE("flat-import-error-file", "IMPORT_ERRFILE"),
    BILL_RUN_PREVIEW("bill-run-preview", "BILLRUN_PREVIEW"),
    REMINDER_PREVIEW("reminder-preview", "REMINDER_PREVIEW"),
    REMINDER_SEND("reminder-send", "REMINDER_SEND"),
    /** The dashboard and the reports together. */
    READS("reads", "READS"),
    /** F-012.1: a bank statement file, looked at or saved; refused files count too. */
    STATEMENT_FILE("statement-file", "STMT_FILE"),
    STATEMENT_ROWS("statement-rows", "STMT_ROWS"),
    STATEMENT_MATCH("statement-match", "STMT_MATCH"),
    /** F-012.1: the start of a record run; its steps do not count. */
    STATEMENT_RECORD("statement-record", "STMT_RECORD");

    private final String key;
    private final String action;

    LimitedRequest(String key, String action) {
        this.key = key;
        this.action = action;
    }

    /** The name in the settings and in the answer ({@code limit}); the limit of a whole society adds {@code -society} in the answer. */
    public String key() {
        return key;
    }

    String action() {
        return action;
    }
}
